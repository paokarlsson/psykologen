package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Headers;
import se.olaslab.psykologen.platform.http.Request;
import se.olaslab.psykologen.platform.json.JsonLimits;
import se.olaslab.psykologen.platform.json.codec.JsonCodec;

import java.io.IOException;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/** Ett anrop på väg genom routern, med avkodad väg, cookies och attribut. */
public final class WebRequest {
    private final Request http;
    private final String path;
    private final JsonLimits jsonLimits;
    private final CookieState cookies;
    private final AtomicBoolean bodyRead;
    private final Map<AttributeKey<?>, Object> attributes;
    private final String scheme;
    private final InetAddress clientAddress;

    WebRequest(Request http, String path, JsonLimits jsonLimits) {
        this(
                http,
                path,
                jsonLimits,
                new CookieState(http.headers()),
                new AtomicBoolean(),
                Map.of(),
                http.scheme(),
                http.remoteAddress().getAddress());
    }

    private WebRequest(
            Request http,
            String path,
            JsonLimits jsonLimits,
            CookieState cookies,
            AtomicBoolean bodyRead,
            Map<AttributeKey<?>, Object> attributes,
            String scheme,
            InetAddress clientAddress) {
        this.http = http;
        this.path = path;
        this.jsonLimits = jsonLimits;
        this.cookies = cookies;
        this.bodyRead = bodyRead;
        this.attributes = attributes;
        this.scheme = scheme;
        this.clientAddress = clientAddress;
    }

    public Request http() {
        return http;
    }

    public String scheme() {
        return scheme;
    }

    public String method() {
        return http.method();
    }

    public String path() {
        return path;
    }

    public List<String> cookieAll(String name) {
        return cookies.cookies().getOrDefault(Objects.requireNonNull(name, "name"), List.of());
    }

    public Headers headers() {
        return http.headers();
    }

    public Optional<MediaType> contentType() {
        return JsonBody.contentType(headers());
    }

    public AcceptHeader accept() {
        try {
            return AcceptHeader.parse(headers().all("Accept"));
        } catch (IllegalArgumentException e) {
            throw new WebException(400, "Invalid Accept header: " + e.getMessage() + ".");
        }
    }

    public MediaType negotiate(MediaType... mediaTypes) {
        var offered = List.of(mediaTypes);
        return accept().negotiate(offered)
                .orElseThrow(
                        () -> {
                            StringBuilder out = new StringBuilder();

                            for (MediaType mediaType : offered) {
                                out.append(out.isEmpty() ? "" : ", ").append(mediaType);
                            }

                            return new WebException(
                                    406,
                                    Text.truncate("Acceptable representations: " + out + ".", 500));
                        });
    }

    public <T> T readJson(JsonCodec<T> codec) throws IOException {
        Objects.requireNonNull(codec, "codec");
        if (!bodyRead.compareAndSet(false, true)) {
            throw new IllegalStateException(
                    "the request body can be read only once and was already read");
        }

        return JsonBody.read(headers(), http.body(), codec, jsonLimits);
    }

    public <T> Optional<T> attribute(AttributeKey<T> key) {
        var attribute = attributes.get(Objects.requireNonNull(key, "key"));
        return attribute == null ? Optional.empty() : Optional.of(key.type().cast(attribute));
    }

    public <T> WebRequest withAttribute(AttributeKey<T> key, T value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        key.type().cast(value);
        Map<AttributeKey<?>, Object> map = new HashMap<>(attributes);
        map.put(key, value);
        return new WebRequest(
                http, path, jsonLimits, cookies, bodyRead, Map.copyOf(map), scheme, clientAddress);
    }

    WebRequest withClient(String scheme, InetAddress clientAddress) {
        return new WebRequest(
                http,
                path,
                jsonLimits,
                cookies,
                bodyRead,
                attributes,
                Objects.requireNonNull(scheme, "scheme"),
                Objects.requireNonNull(clientAddress, "clientAddress"));
    }

    @Override
    public String toString() {
        return Text.escape(http.method(), 40) + " " + Text.escape(path, 200);
    }
}
