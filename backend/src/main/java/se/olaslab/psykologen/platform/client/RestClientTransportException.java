package se.olaslab.psykologen.platform.client;

import java.net.URI;

/** Inget helt svar kom: anslutningen misslyckades, bröts eller tog för lång tid. */
public final class RestClientTransportException extends RestClientException {
    private static final long serialVersionUID = 1L;
    private final boolean timedOut;

    RestClientTransportException(
            String method, URI uri, String message, boolean timedOut, Throwable cause) {
        super(method, uri, message, cause);
        this.timedOut = timedOut;
    }

    public boolean timedOut() {
        return timedOut;
    }
}
