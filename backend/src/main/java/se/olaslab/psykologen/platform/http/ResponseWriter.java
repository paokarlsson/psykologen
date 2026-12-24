package se.olaslab.psykologen.platform.http;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Skriver svar till anslutningen. */
final class ResponseWriter {
    static final DateTimeFormatter IMF_FIXDATE =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
                    .withZone(ZoneOffset.UTC);
    private static final byte[] CONTINUE =
            "HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
    private final OutputStream wire;
    private boolean committed;

    ResponseWriter(OutputStream wire) {
        this.wire = wire;
    }

    boolean committed() {
        return committed;
    }

    void reset() {
        committed = false;
    }

    void sendContinue() throws IOException {
        wire.write(CONTINUE);
        wire.flush();
    }

    void send(Response response, boolean headOnly, boolean close) throws IOException {
        int status = response.status();
        switch (response.body()) {
            case ResponseBody.Empty empty:
                commit(
                        head(
                                response,
                                status != 204 && status != 304 ? "Content-Length: 0" : null,
                                close));
                wire.flush();
                break;
            case ResponseBody.Bytes bytes:
                commit(head(response, "Content-Length: " + bytes.length(), close));
                if (!headOnly) {
                    wire.write(bytes.unsafeArray());
                }

                wire.flush();
                break;
        }
    }

    private void commit(byte[] bytes) throws IOException {
        committed = true;
        wire.write(bytes);
    }

    static byte[] head(Response response, String framing, boolean close) {
        StringBuilder out = new StringBuilder(256);
        out.append("HTTP/1.1 ")
                .append(response.status())
                .append(' ')
                .append(reason(response.status()))
                .append("\r\n");
        out.append("Date: ")
                .append(IMF_FIXDATE.format(ZonedDateTime.now(ZoneOffset.UTC)))
                .append("\r\n");

        for (Headers.Field field : response.headers().fields()) {
            out.append(field.name()).append(": ").append(field.value()).append("\r\n");
        }

        if (framing != null) {
            out.append(framing).append("\r\n");
        }

        if (close) {
            out.append("Connection: close\r\n");
        }

        out.append("\r\n");
        return out.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    static String reason(int status) {
        return switch (status) {
            case 200 -> "OK";
            case 201 -> "Created";
            case 202 -> "Accepted";
            case 203 -> "Non-Authoritative Information";
            case 204 -> "No Content";
            case 205 -> "Reset Content";
            case 206 -> "Partial Content";
            case 300 -> "Multiple Choices";
            case 301 -> "Moved Permanently";
            case 302 -> "Found";
            case 303 -> "See Other";
            case 304 -> "Not Modified";
            case 307 -> "Temporary Redirect";
            case 308 -> "Permanent Redirect";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 406 -> "Not Acceptable";
            case 408 -> "Request Timeout";
            case 409 -> "Conflict";
            case 410 -> "Gone";
            case 411 -> "Length Required";
            case 412 -> "Precondition Failed";
            case 413 -> "Content Too Large";
            case 414 -> "URI Too Long";
            case 415 -> "Unsupported Media Type";
            case 416 -> "Range Not Satisfiable";
            case 417 -> "Expectation Failed";
            case 422 -> "Unprocessable Content";
            case 426 -> "Upgrade Required";
            case 428 -> "Precondition Required";
            case 429 -> "Too Many Requests";
            case 431 -> "Request Header Fields Too Large";
            case 500 -> "Internal Server Error";
            case 501 -> "Not Implemented";
            case 502 -> "Bad Gateway";
            case 503 -> "Service Unavailable";
            case 504 -> "Gateway Timeout";
            case 505 -> "HTTP Version Not Supported";
            default -> "";
        };
    }
}
