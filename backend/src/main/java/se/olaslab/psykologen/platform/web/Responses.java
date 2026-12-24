package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Response;
import se.olaslab.psykologen.platform.json.Json;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;

/** Vanliga svar. */
public final class Responses {
    private static final String JSON = MediaType.APPLICATION_JSON.toString();

    private Responses() {}

    public static Response json(WebRequest webRequest, int status, JsonValue value) {
        Objects.requireNonNull(value, "value");
        webRequest.negotiate(MediaType.APPLICATION_JSON);
        return body(status, value);
    }

    public static Response withCookie(Response response, ResponseCookie cookie) {
        Objects.requireNonNull(response, "response");
        Objects.requireNonNull(cookie, "cookie");
        return response.withHeader("Set-Cookie", cookie.headerValue());
    }

    private static Response body(int status, JsonValue value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        try {
            Json.writeUtf8(value, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        return Response.bytes(status, JSON, out.toByteArray());
    }
}
