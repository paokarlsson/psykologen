package se.olaslab.psykologen.platform.json;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;

/** Ett JSON-objekt som behåller medlemmarnas ordning. Oföränderligt. */
public final class JsonObject implements JsonValue {
    private static final JsonObject EMPTY = new JsonObject(new LinkedHashMap<>());
    private final SequencedMap<String, JsonValue> members;
    private final int hash;
    private final String path;

    private JsonObject(SequencedMap<String, JsonValue> map) {
        this(Collections.unmodifiableSequencedMap(copy(map)), hashOf(map), "$");
    }

    private static LinkedHashMap<String, JsonValue> copy(SequencedMap<String, JsonValue> map) {
        LinkedHashMap<String, JsonValue> result = LinkedHashMap.newLinkedHashMap(map.size());
        result.putAll(map);
        return result;
    }

    private JsonObject(SequencedMap<String, JsonValue> members, int hash, String path) {
        this.members = members;
        this.hash = hash;
        this.path = path;
    }

    static JsonObject parsed(LinkedHashMap<String, JsonValue> map) {
        return map.isEmpty() ? EMPTY : new JsonObject(map);
    }

    private static int hashOf(SequencedMap<String, JsonValue> map) {
        int hash = 0;

        for (var entry : map.entrySet()) {
            hash += (entry.getKey()).hashCode() ^ (entry.getValue()).hashCode();
        }

        return hash;
    }

    public static JsonObject of() {
        return EMPTY;
    }

    public static Builder builder() {
        return new Builder();
    }

    public SequencedMap<String, JsonValue> members() {
        return members;
    }

    public int size() {
        return members.size();
    }

    public boolean isEmpty() {
        return members.isEmpty();
    }

    public boolean contains(String name) {
        return members.containsKey(name);
    }

    public JsonValue get(String name) {
        return withPath(required(name, "value"), Paths.member(path, name));
    }

    public String string(String name) {
        JsonValue required = required(name, "string");
        if (required instanceof JsonString jsonString) {
            return jsonString.value();
        }

        throw JsonAccessException.wrongType(Paths.member(path, name), "string", required);
    }

    public JsonNumber number(String name) {
        JsonValue required = required(name, "number");
        if (required instanceof JsonNumber jsonNumber) {
            return jsonNumber;
        }

        throw JsonAccessException.wrongType(Paths.member(path, name), "number", required);
    }

    public boolean bool(String name) {
        JsonValue required = required(name, "boolean");
        if (required instanceof JsonBoolean jsonBoolean) {
            return jsonBoolean.value();
        }

        throw JsonAccessException.wrongType(Paths.member(path, name), "boolean", required);
    }

    public JsonObject object(String name) {
        String member = Paths.member(path, name);
        JsonValue required = required(name, "object");
        if (required instanceof JsonObject object) {
            return object.at(member);
        }

        throw JsonAccessException.wrongType(member, "object", required);
    }

    public JsonArray array(String name) {
        String member = Paths.member(path, name);
        JsonValue required = required(name, "array");
        if (required instanceof JsonArray array) {
            return array.at(member);
        }

        throw JsonAccessException.wrongType(member, "array", required);
    }

    private JsonValue required(String name, String expected) {
        JsonValue member = members.get(Objects.requireNonNull(name, "name"));
        if (member == null) {
            throw JsonAccessException.missing(Paths.member(path, name), expected);
        }

        return member;
    }

    JsonObject at(String path) {
        return path.equals(this.path) ? this : new JsonObject(members, hash, path);
    }

    static JsonValue withPath(JsonValue value, String path) {
        return (switch (value) {
            case JsonObject object -> object.at(path);
            case JsonArray array -> array.at(path);
            default -> value;
        });
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof JsonObject object && Equality.equal(this, object);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return Json.write(this);
    }

    public static final class Builder {
        private final LinkedHashMap<String, JsonValue> members = new LinkedHashMap<>();

        private Builder() {}

        public Builder put(String name, JsonValue value) {
            JsonString.checkText(name, "member name");
            Objects.requireNonNull(value, "value");
            if (members.putIfAbsent(name, value) != null) {
                throw new IllegalArgumentException("duplicate member name " + Text.excerpt(name));
            }

            return this;
        }

        public Builder put(String name, String value) {
            return put(name, JsonString.of(value));
        }

        public Builder put(String name, long number) {
            return put(name, JsonNumber.of(number));
        }

        public Builder put(String name, boolean bool) {
            return put(name, JsonBoolean.of(bool));
        }

        public JsonObject build() {
            return members.isEmpty() ? JsonObject.EMPTY : new JsonObject(members);
        }
    }
}
