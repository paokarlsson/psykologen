package se.olaslab.psykologen.platform.json;

/** JSON-värdet {@code null}. */
public enum JsonNull implements JsonValue {
    INSTANCE;

    @Override
    public String toString() {
        return "null";
    }
}
