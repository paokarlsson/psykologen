package se.olaslab.psykologen.platform.http;

/** Ett anrop som bryter mot HTTP, med den status det ska besvaras med. */
final class ProtocolException extends Exception {
    private static final long serialVersionUID = 1L;
    private final int status;

    ProtocolException(int status, String message) {
        super(message, null, false, false);
        this.status = status;
    }

    int status() {
        return status;
    }
}
