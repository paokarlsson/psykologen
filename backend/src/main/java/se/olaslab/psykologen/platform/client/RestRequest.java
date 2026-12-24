package se.olaslab.psykologen.platform.client;

import se.olaslab.psykologen.platform.json.Json;
import se.olaslab.psykologen.platform.json.JsonParseException;
import se.olaslab.psykologen.platform.json.JsonValue;
import se.olaslab.psykologen.platform.json.codec.JsonCodec;
import se.olaslab.psykologen.platform.json.codec.JsonMappingException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Ett anrop som byggs upp steg för steg och sedan skickas. */
public final class RestRequest {
    private static final String JSON_TYPE = "application/json";
    private final RestClient client;
    private final String method;
    private final URI uri;
    private final byte[] body;

    RestRequest(RestClient client, String method, URI uri, byte[] body) {
        this.client = client;
        this.method = method;
        this.uri = uri;
        this.body = body;
    }

    public <T> RestRequest json(T value, JsonCodec<T> codec) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(codec, "codec");
        return withBody(codec.encode(value));
    }

    private RestRequest withBody(JsonValue body) {
        return new RestRequest(
                client, method, uri, Json.write(body).getBytes(StandardCharsets.UTF_8));
    }

    public <T> T retrieve(JsonCodec<T> codec) {
        Objects.requireNonNull(codec, "codec");
        RestClient.Success success = client.exchange(this);
        JsonValue json = parse(success);

        try {
            return codec.decode(json);
        } catch (JsonMappingException e) {
            throw unusable(success, "the response body does not fit the codec", e);
        }
    }

    private JsonValue parse(RestClient.Success success) {
        try {
            return Json.parse(success.body(), client.jsonLimits());
        } catch (JsonParseException e) {
            String problem =
                    success.body().length == 0
                            ? "the response body is empty, not JSON"
                            : "the response body is not JSON";
            throw unusable(success, problem, e);
        }
    }

    private RestClientResponseException unusable(
            RestClient.Success success, String problem, RuntimeException cause) {
        return RestClientResponseException.of(
                this,
                success.status(),
                success.headers(),
                success.body(),
                success.body().length,
                false,
                problem,
                cause);
    }

    List<HeaderRules.Header> effectiveHeaders() {
        List<HeaderRules.Header> result = new ArrayList<>(client.defaultHeaders());
        if (body != null) {
            result.add(new HeaderRules.Header("Content-Type", JSON_TYPE));
        }

        if (result.stream().noneMatch(header -> HeaderRules.sameName(header.name(), "Accept"))) {
            result.add(new HeaderRules.Header("Accept", JSON_TYPE));
        }

        return result;
    }

    List<String> secrets() {
        List<String> secrets = new ArrayList<>();

        for (HeaderRules.Header defaultHeader : client.defaultHeaders()) {
            addHeaderSecrets(secrets, defaultHeader);
        }

        if (uri.getRawQuery() != null) {
            secrets.add(uri.getRawQuery());
        }

        if (body != null) {
            String utf8 = new String(body, StandardCharsets.UTF_8);
            secrets.add(utf8);
            String latin1 = new String(body, StandardCharsets.ISO_8859_1);
            if (!latin1.equals(utf8)) {
                secrets.add(latin1);
            }
        }

        secrets.removeIf(String::isEmpty);
        return secrets;
    }

    private static void addHeaderSecrets(List<String> values, HeaderRules.Header header) {
        String value = header.value();
        values.add(value);
        int space = value.indexOf(' ');
        if (HeaderRules.sameName(header.name(), "Authorization") && space >= 0) {
            values.add(value.substring(space + 1).strip());
        }
    }

    String method() {
        return method;
    }

    URI uri() {
        return uri;
    }

    byte[] body() {
        return body;
    }

    @Override
    public String toString() {
        return "RestRequest["
                + method
                + " "
                + Uris.withoutQuery(uri)
                + ", headers "
                + effectiveHeaders().stream().map(HeaderRules.Header::name).toList()
                + (body == null ? ", no body" : ", body " + body.length + " bytes")
                + "]";
    }
}
