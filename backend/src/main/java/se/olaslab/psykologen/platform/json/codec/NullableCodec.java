package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonNull;
import se.olaslab.psykologen.platform.json.JsonValue;

/** En codec som också tar emot {@code null}. */
final class NullableCodec<T> extends JsonCodec<T> {
    private final JsonCodec<T> inner;

    NullableCodec(JsonCodec<T> inner) {
        this.inner = inner;
    }

    @Override
    T decodeAt(JsonValue value, Path path, Decoding decoding) {
        return value instanceof JsonNull ? null : inner.decodeAt(value, path, decoding);
    }

    @Override
    JsonValue encodeAt(T value, Path path, Encoding encoding) {
        return (value == null ? JsonNull.INSTANCE : inner.encodeAt(value, path, encoding));
    }
}
