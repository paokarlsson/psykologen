package se.olaslab.psykologen.platform.http;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Buffrad läsning från en anslutning, med tidsgräns per läsning eller för hela huvudet. */
final class ConnectionInput {
    private final Socket socket;
    private final InputStream in;
    private final byte[] buffer = new byte[8192];
    private byte[] line = new byte[256];
    private int pos;
    private int end;
    private boolean deadlineMode;
    private long deadlineNanos;
    private int timeoutMillis = 1;
    private int appliedTimeout = -1;

    ConnectionInput(Socket socket) throws IOException {
        this.socket = socket;
        in = socket.getInputStream();
    }

    void timeoutPerRead(int timeoutMillis) {
        deadlineMode = false;
        this.timeoutMillis = timeoutMillis;
    }

    void deadline(long deadlineNanos) {
        deadlineMode = true;
        this.deadlineNanos = deadlineNanos;
    }

    int buffered() {
        return end - pos;
    }

    private boolean fill() throws IOException {
        if (pos == end) {
            pos = 0;
            end = 0;
        } else if (end == buffer.length) {
            System.arraycopy(buffer, pos, buffer, 0, end - pos);
            end = end - pos;
            pos = 0;
        }

        long now = System.nanoTime();
        int timeout = timeoutMillis;
        if (deadlineMode) {
            long remainingNanos = deadlineNanos - now;
            if (remainingNanos <= 0L) {
                throw new SocketTimeoutException("header timeout");
            }

            timeout =
                    (int)
                            Math.min(
                                    2147483647L,
                                    Math.max(1L, (remainingNanos + 999999L) / 1000000L));
        }

        if (timeout != this.appliedTimeout) {
            socket.setSoTimeout(timeout);
            this.appliedTimeout = timeout;
        }

        int count = in.read(buffer, end, buffer.length - end);
        if (count < 0) {
            return false;
        }

        end += count;
        return true;
    }

    int read() throws IOException {
        return pos == end && !fill() ? -1 : buffer[pos++] & 0xFF;
    }

    boolean await() throws IOException {
        return pos < end || fill();
    }

    int read(byte[] bytes, int offset, int length) throws IOException {
        if (length == 0) {
            return 0;
        }

        if (pos == end && !fill()) {
            return -1;
        }

        int count = Math.min(length, end - pos);
        System.arraycopy(buffer, pos, bytes, offset, count);
        pos += count;
        return count;
    }

    String readLine(int maxLength, int status, String what) throws IOException, ProtocolException {
        int length = 0;

        while (true) {
            int b = read();
            if (b < 0) {
                throw new EOFException("connection closed inside the " + what);
            }

            if (b == 13) {
                int next = read();
                if (next == 10) {
                    return new String(line, 0, length, StandardCharsets.ISO_8859_1);
                }

                if (next < 0) {
                    throw new EOFException("connection closed inside the " + what);
                }

                throw new ProtocolException(400, "CR without LF in the " + what);
            }

            if (b == 10) {
                throw new ProtocolException(400, "LF without CR in the " + what);
            }

            if (length >= maxLength) {
                throw new ProtocolException(status, what + " longer than " + maxLength + " bytes");
            }

            if (length == line.length) {
                line = Arrays.copyOf(line, (int) Math.min((long) maxLength, 2L * line.length));
            }

            line[length++] = (byte) b;
        }
    }
}
