package se.olaslab.psykologen.platform.http;

import java.io.IOException;

/** Kroppen gick inte att läsa. Servern svarar med {@link #status}. */
public final class RequestBodyException extends IOException {
    private static final long serialVersionUID = 1L;
    private final int status;

    RequestBodyException(int status, String message) {
        super(message);
        this.status = status;
    }

    RequestBodyException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
