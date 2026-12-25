package se.olaslab.psykologen.platform.http;

/** Hur stora anrop servern tar emot, och hur många anslutningar samtidigt. */
public record HttpLimits(
        int maxRequestLineLength,
        int maxHeaderSectionSize,
        int maxHeaderCount,
        long maxBodySize,
        int maxConnections) {
    public static final HttpLimits DEFAULT = new HttpLimits(8192, 16384, 100, 10485760L, 10000);

    public HttpLimits(
            int maxRequestLineLength,
            int maxHeaderSectionSize,
            int maxHeaderCount,
            long maxBodySize,
            int maxConnections) {
        positive("maxRequestLineLength", maxRequestLineLength);
        positive("maxHeaderSectionSize", maxHeaderSectionSize);
        positive("maxHeaderCount", maxHeaderCount);
        positive("maxBodySize", maxBodySize);
        positive("maxConnections", maxConnections);
        this.maxRequestLineLength = maxRequestLineLength;
        this.maxHeaderSectionSize = maxHeaderSectionSize;
        this.maxHeaderCount = maxHeaderCount;
        this.maxBodySize = maxBodySize;
        this.maxConnections = maxConnections;
    }

    private static void positive(String name, long value) {
        if (value < 1L) {
            throw new IllegalArgumentException(name + " must be at least 1, was " + value);
        }
    }
}
