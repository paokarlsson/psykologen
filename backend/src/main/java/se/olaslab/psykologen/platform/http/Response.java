package se.olaslab.psykologen.platform.http;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/** Ett HTTP-svar. Längd, datum och anslutningshuvuden sätts av servern. */
public record Response(int status, Headers headers, ResponseBody body) {
    static final List<String> RESERVED =
            List.of("Content-Length", "Transfer-Encoding", "Connection", "Date");

    public Response(int status, Headers headers, ResponseBody body) {
        Objects.requireNonNull(headers, "headers");
        Objects.requireNonNull(body, "body");
        if (status >= 100 && status <= 199) {
            throw new IllegalArgumentException(
                    "status "
                            + status
                            + ": informational (1xx) responses are not supported; 100 Continue is"
                            + " sent by the server and upgrades (101) are not available");
        }

        if (status < 200 || status > 599) {
            throw new IllegalArgumentException("status must be between 200 and 599, was " + status);
        }

        for (Headers.Field field : headers.fields()) {
            for (String reserved : RESERVED) {
                if (field.name().equalsIgnoreCase(reserved)) {
                    throw new IllegalArgumentException(
                            "header "
                                    + field.name()
                                    + " is set by the server and must not be in a response");
                }
            }
        }

        if (hasNoContent(status) && !(body instanceof ResponseBody.Empty)) {
            throw new IllegalArgumentException(
                    "status "
                            + status
                            + " has no content (RFC 9110 15.3.5, 15.3.6, 15.4.5); use"
                            + " Response.status("
                            + status
                            + ")");
        }

        this.status = status;
        this.headers = headers;
        this.body = body;
    }

    static boolean hasNoContent(int status) {
        return status == 204 || status == 205 || status == 304;
    }

    public static Response text(int status, String text) {
        return bytes(status, "text/plain; charset=utf-8", text.getBytes(StandardCharsets.UTF_8));
    }

    public static Response bytes(int status, String contentType, byte[] bytes) {
        return new Response(
                status, Headers.of("Content-Type", contentType), new ResponseBody.Bytes(bytes));
    }

    public static Response status(int status) {
        return new Response(status, Headers.EMPTY, ResponseBody.EMPTY);
    }

    public Response withHeader(String name, String value) {
        return new Response(status, headers.with(name, value), body);
    }
}
