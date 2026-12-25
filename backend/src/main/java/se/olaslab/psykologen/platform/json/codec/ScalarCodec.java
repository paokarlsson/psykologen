package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.Objects;

/** Codec för ett enkelt värde. */
final class ScalarCodec<T> extends JsonCodec<T> {
    private final Reader<T> reader;
    private final Writer<T> writer;

    ScalarCodec(Reader<T> reader, Writer<T> writer) {
        this.reader = Objects.requireNonNull(reader, "reader");
        this.writer = Objects.requireNonNull(writer, "writer");
    }

    @Override
    T decodeAt(JsonValue value, Path path, Decoding decoding) {
        try {
            return reader.read(value);
        } catch (Rejected e) {
            decoding.report(path, e.getMessage());
            return null;
        }
    }

    @Override
    JsonValue encodeAt(T value, Path path, Encoding encoding) {
        if (value == null) {
            throw Encoding.nullValue(path);
        }

        try {
            return writer.write(value);
        } catch (Rejected e) {
            throw Encoding.fail(path, e.getMessage());
        }
    }

    @FunctionalInterface
    interface Reader<T> {
        T read(JsonValue value) throws Rejected;
    }

    static final class Rejected extends Exception {
        private static final long serialVersionUID = 1L;

        Rejected(String message) {
            super(message, null, false, false);
        }
    }

    @FunctionalInterface
    interface Writer<T> {
        JsonValue write(T value) throws Rejected;
    }
}
