package se.olaslab.psykologen.platform.client;

import java.net.URI;
import java.util.Objects;

/** Ett anrop som misslyckades: antingen ett felsvar eller inget svar alls. */
public abstract sealed class RestClientException extends RuntimeException
        permits RestClientResponseException, RestClientTransportException {
    private static final long serialVersionUID = 1L;
    public static final int MAX_MESSAGE = 1000;
    static final int MAX_MESSAGE_URI = 400;
    private final String method;
    private final URI uri;

    RestClientException(String method, URI uri, String message, Throwable cause) {
        super(message(method, uri, message), cause);
        this.method = Objects.requireNonNull(method, "method");
        this.uri = Objects.requireNonNull(uri, "uri");
    }

    static String message(String method, URI uri, String what) {
        String target = method + " " + Text.limit(Uris.withoutQuery(uri), MAX_MESSAGE_URI) + ": ";
        return Text.limit(Text.ascii(target + what), MAX_MESSAGE);
    }
}
