package se.olaslab.psykologen.platform.client;

import java.net.URI;
import java.net.http.HttpHeaders;
import java.util.Map;
import java.util.Objects;

/** Tjänsten svarade, men med en annan status än 2xx eller med en kropp som inte gick att läsa. */
public final class RestClientResponseException extends RestClientException {
    private static final long serialVersionUID = 1L;
    private static final HttpHeaders NO_HEADERS = HttpHeaders.of(Map.of(), (name, value) -> true);
    private final int status;
    private final transient HttpHeaders headers;

    private RestClientResponseException(
            String method,
            URI uri,
            int status,
            HttpHeaders headers,
            String safeExcerpt,
            String message,
            Throwable cause) {
        super(
                method,
                uri,
                "status "
                        + status
                        + ": "
                        + message
                        + (safeExcerpt.isEmpty() ? "" : ": " + safeExcerpt),
                cause);
        this.status = status;
        this.headers = Objects.requireNonNull(headers, "headers");
    }

    static RestClientResponseException of(
            RestRequest restRequest,
            int status,
            HttpHeaders headers,
            byte[] body,
            int length,
            boolean cut,
            String what,
            Throwable cause) {
        return new RestClientResponseException(
                restRequest.method(),
                restRequest.uri(),
                status,
                headers,
                Text.excerpt(body, length, cut, restRequest.secrets()),
                what,
                cause);
    }

    public int status() {
        return status;
    }

    public HttpHeaders headers() {
        return headers == null ? NO_HEADERS : headers;
    }
}
