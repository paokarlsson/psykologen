package se.olaslab.psykologen.platform.http;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.util.Objects;

/** Anropets kropp, med känd längd eller uppdelad i chunks (RFC 9112, avsnitt 6 och 7). */
final class BodyStream extends InputStream {
    static final int MAX_CHUNK_LINE = 4096;
    private final ConnectionInput in;
    private final RequestParser.Framing framing;
    private final HttpLimits limits;
    private final int readTimeoutMillis;
    private final FirstRead firstRead;
    private long remaining;
    private long total;
    private boolean chunkDataPending;
    private boolean started;
    private boolean finished;
    private boolean over;
    private RequestBodyException failure;

    BodyStream(
            ConnectionInput in,
            RequestParser.Head head,
            HttpLimits limits,
            int readTimeoutMillis,
            FirstRead firstRead) {
        this.in = in;
        framing = head.framing();
        this.limits = limits;
        this.readTimeoutMillis = readTimeoutMillis;
        this.firstRead = firstRead;
        remaining = framing == RequestParser.Framing.LENGTH ? head.contentLength() : 0L;
        finished = framing == RequestParser.Framing.NONE;
    }

    boolean started() {
        return started;
    }

    boolean finished() {
        return finished;
    }

    RequestBodyException failure() {
        return failure;
    }

    void end() {
        over = true;
    }

    @Override
    public int read() throws IOException {
        byte[] bytes = new byte[1];
        int count = read(bytes, 0, 1);
        return count < 0 ? -1 : bytes[0] & 0xFF;
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, bytes.length);
        if (over) {
            throw new IOException(
                    "the request is over; the body can only be read while the handler runs");
        }

        return readBody(bytes, offset, length);
    }

    private int readBody(byte[] bytes, int offset, int length) throws IOException {
        if (failure != null) {
            throw failure;
        }

        if (length == 0) {
            return 0;
        }

        if (finished) {
            return -1;
        }

        if (!started) {
            started = true;
            firstRead.run();
        }

        in.timeoutPerRead(readTimeoutMillis);

        try {
            if (framing == RequestParser.Framing.CHUNKED && remaining == 0L) {
                nextChunk();
                if (finished) {
                    return -1;
                }
            }

            int count = in.read(bytes, offset, (int) Math.min((long) length, remaining));
            if (count < 0) {
                throw fail(
                        new RequestBodyException(
                                400, "the connection closed inside the request body"));
            }

            remaining -= count;
            if (remaining == 0L) {
                if (framing == RequestParser.Framing.LENGTH) {
                    finished = true;
                } else {
                    chunkDataPending = true;
                }
            }

            return count;
        } catch (RequestBodyException e) {
            throw e;
        } catch (SocketTimeoutException e) {
            throw fail(
                    new RequestBodyException(
                            408,
                            "no progress reading the request body within the read timeout",
                            e));
        } catch (EOFException e) {
            throw fail(
                    new RequestBodyException(
                            400, "the connection closed inside the request body", e));
        } catch (ProtocolException e) {
            throw fail(new RequestBodyException(e.status(), e.getMessage()));
        } catch (IOException e) {
            throw fail(new RequestBodyException(400, "reading the request body failed", e));
        }
    }

    private RequestBodyException fail(RequestBodyException failure) {
        this.failure = failure;
        return failure;
    }

    private void nextChunk() throws IOException, ProtocolException {
        if (chunkDataPending) {
            int cr = in.read();
            int lf = cr < 0 ? -1 : in.read();
            if (cr < 0 || lf < 0) {
                throw new EOFException();
            }

            if (cr != 13 || lf != 10) {
                throw new ProtocolException(400, "chunk data not followed by CRLF (RFC 9112 7.1)");
            }

            chunkDataPending = false;
        }

        String line = in.readLine(MAX_CHUNK_LINE, 400, "chunk-size line");
        long size = chunkSize(line);
        if (size == 0L) {
            RequestParser.headerSection(in, limits, "trailer section");
            finished = true;
        } else if (size > limits.maxBodySize() - total) {
            throw new ProtocolException(413, "chunked body over maxBodySize (RFC 9110 15.5.14)");
        } else {
            total += size;
            this.remaining = size;
        }
    }

    static long chunkSize(String text) throws ProtocolException {
        int pos = 0;

        long result;
        for (result = 0L; pos < text.length() && Syntax.isHexDigit(text.charAt(pos)); pos++) {
            if (result > 576460752303423487L) {
                throw new ProtocolException(
                        400, "chunk size does not fit in 63 bits (RFC 9112 7.1)");
            }

            result = result << 4 | Character.digit(text.charAt(pos), 16);
        }

        if (pos == 0) {
            throw new ProtocolException(400, "chunk size is not hexadecimal digits (RFC 9112 7.1)");
        }

        if (pos < text.length() && !extensions(text, pos)) {
            throw new ProtocolException(
                    400, "malformed chunk size or chunk extension (RFC 9112 7.1.1)");
        }

        return result;
    }

    private static boolean extensions(String text, int pos) {
        int length = text.length();

        while (pos < length) {
            pos = skipWhitespace(text, pos);
            if (pos >= length || text.charAt(pos) != ';') {
                return false;
            }

            pos = skipWhitespace(text, pos + 1);
            int nameStart = pos;

            while (pos < length && Syntax.isTchar(text.charAt(pos))) {
                pos++;
            }

            if (pos == nameStart) {
                return false;
            }

            pos = skipWhitespace(text, pos);
            if (pos < length && text.charAt(pos) == '=') {
                pos = skipWhitespace(text, pos + 1);
                if (pos < length && text.charAt(pos) == '"') {
                    pos = quotedStringEnd(text, pos);
                    if (pos < 0) {
                        return false;
                    }
                } else {
                    int valueStart = pos;

                    while (pos < length && Syntax.isTchar(text.charAt(pos))) {
                        pos++;
                    }

                    if (pos == valueStart) {
                        return false;
                    }
                }
            } else {
                pos = pos;
            }
        }

        return true;
    }

    private static int skipWhitespace(String text, int pos) {
        while (pos < text.length() && Syntax.isWhitespace(text.charAt(pos))) {
            pos++;
        }

        return pos;
    }

    private static int quotedStringEnd(String text, int pos) {
        pos++;

        for (; pos < text.length(); pos++) {
            char c = text.charAt(pos);
            if (c == '"') {
                return pos + 1;
            }

            if (c == '\\') {
                pos++;
                if (pos >= text.length() || !Syntax.isFieldValueChar(text.charAt(pos))) {
                    return -1;
                }
            } else if (!Syntax.isFieldValueChar(c)) {
                return -1;
            }
        }

        return -1;
    }

    boolean skipRest() {
        if (failure != null) {
            return false;
        }

        byte[] bytes = new byte[8192];
        started = true;

        try {
            while (readBody(bytes, 0, bytes.length) >= 0) {}

            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public void close() {}

    interface FirstRead {
        void run() throws IOException;
    }
}
