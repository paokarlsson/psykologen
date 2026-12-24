package se.olaslab.psykologen.platform.json;

/** Ett värde saknas eller har en annan typ än den som efterfrågades. */
public final class JsonAccessException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public static final String MISSING = "missing";
    public static final String OUT_OF_BOUNDS = "out of bounds";
    private final String path;
    private final String expected;
    private final String actual;

    JsonAccessException(String path, String expected, String actual, String message) {
        super(path + ": expected " + expected + " but " + message);
        this.path = path;
        this.expected = expected;
        this.actual = actual;
    }

    static JsonAccessException wrongType(String path, String expected, JsonValue value) {
        String typeName = Text.typeName(value);
        return new JsonAccessException(path, expected, typeName, "found " + typeName);
    }

    static JsonAccessException missing(String path, String expected) {
        return new JsonAccessException(path, expected, MISSING, "the member is missing");
    }

    static JsonAccessException outOfBounds(String path, String expected, int index) {
        return new JsonAccessException(
                path,
                expected,
                OUT_OF_BOUNDS,
                "the index is out of bounds (the array has "
                        + index
                        + " element"
                        + (index == 1 ? ")" : "s)"));
    }
}
