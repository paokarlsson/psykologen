package se.olaslab.psykologen.platform.json;

/** Hur stor och djupt nästlad JSON läsaren tar emot. */
public record JsonLimits(
        int maxDepth, int maxStringLength, int maxNumberLength, int maxEntries, long maxInputSize) {
    public static final JsonLimits DEFAULT = new JsonLimits(512, 1048576, 1000, 100000, 4194304L);

    public JsonLimits(
            int maxDepth,
            int maxStringLength,
            int maxNumberLength,
            int maxEntries,
            long maxInputSize) {
        positive("maxDepth", maxDepth);
        positive("maxStringLength", maxStringLength);
        positive("maxNumberLength", maxNumberLength);
        positive("maxEntries", maxEntries);
        positive("maxInputSize", maxInputSize);
        this.maxDepth = maxDepth;
        this.maxStringLength = maxStringLength;
        this.maxNumberLength = maxNumberLength;
        this.maxEntries = maxEntries;
        this.maxInputSize = maxInputSize;
    }

    private static void positive(String name, long value) {
        if (value < 1L) {
            throw new IllegalArgumentException(name + " must be at least 1, was " + value);
        }
    }

    public JsonLimits withMaxInputSize(long maxInputSize) {
        return new JsonLimits(maxDepth, maxStringLength, maxNumberLength, maxEntries, maxInputSize);
    }
}
