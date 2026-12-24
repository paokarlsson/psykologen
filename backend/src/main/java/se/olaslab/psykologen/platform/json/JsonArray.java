package se.olaslab.psykologen.platform.json;

import java.util.List;

/** En JSON-array. Oföränderlig. */
public final class JsonArray implements JsonValue {
    private static final JsonArray EMPTY = new JsonArray(List.of());
    private final List<JsonValue> values;
    private final int hash;
    private final String path;

    private JsonArray(List<? extends JsonValue> values) {
        this(List.copyOf(values), "$");
    }

    private JsonArray(List<JsonValue> values, String path) {
        this(values, hashOf(values), path);
    }

    private JsonArray(List<JsonValue> values, int hash, String path) {
        this.values = values;
        this.hash = hash;
        this.path = path;
    }

    static JsonArray parsed(List<JsonValue> values) {
        return values.isEmpty() ? EMPTY : new JsonArray(values);
    }

    private static int hashOf(List<JsonValue> values) {
        int hash = 1;

        for (JsonValue value : values) {
            hash = 31 * hash + value.hashCode();
        }

        return hash;
    }

    public static JsonArray of(JsonValue... values) {
        return copyOf(List.of(values));
    }

    public static JsonArray copyOf(List<? extends JsonValue> values) {
        return values.isEmpty() ? EMPTY : new JsonArray(values);
    }

    public List<JsonValue> values() {
        return values;
    }

    public int size() {
        return values.size();
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public JsonObject object(int index) {
        String element = Paths.element(path, index);
        JsonValue required = required(index, "object");
        if (required instanceof JsonObject object) {
            return object.at(element);
        }

        throw JsonAccessException.wrongType(element, "object", required);
    }

    private JsonValue required(int index, String expected) {
        if (index >= 0 && index < values.size()) {
            return values.get(index);
        }

        throw JsonAccessException.outOfBounds(Paths.element(path, index), expected, values.size());
    }

    JsonArray at(String path) {
        return path.equals(this.path) ? this : new JsonArray(values, hash, path);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof JsonArray array && Equality.equal(this, array);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return Json.write(this);
    }
}
