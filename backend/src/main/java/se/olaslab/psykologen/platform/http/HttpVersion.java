package se.olaslab.psykologen.platform.http;

/** De HTTP-versioner servern förstår. */
public enum HttpVersion {
    HTTP_1_0("HTTP/1.0"),
    HTTP_1_1("HTTP/1.1");

    private final String text;

    private HttpVersion(String text) {
        this.text = text;
    }

    public String text() {
        return text;
    }
}
