package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonNull;
import se.olaslab.psykologen.platform.json.JsonString;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** En medlem i ett JSON-objekt: namnet, hur den läses ur objektet och dess codec. */
public final class Field<R, T> {
    private final String name;
    private final Slot<T> slot;
    private final Function<? super R, ? extends T> getter;

    Field(String name, Slot<T> slot, Function<? super R, ? extends T> getter) {
        JsonString.of(Objects.requireNonNull(name, "name"));
        this.name = name;
        this.slot = slot;
        this.getter = Objects.requireNonNull(getter, "getter");
    }

    public String name() {
        return name;
    }

    public Field<R, T> orElse(T fallback) {
        return switch (slot) {
            case Required required ->
                    new Field(name, new WithDefault<>(required.codec(), fallback), getter);
            case WithDefault withDefault ->
                    new Field(name, new WithDefault<>(withDefault.codec(), fallback), getter);
            case Optionally optionally ->
                    throw new IllegalStateException(
                            "optional field "
                                    + Messages.excerpt(name)
                                    + " is already Optional.empty() when missing; orElse applies to"
                                    + " field(...)");
        };
    }

    Slot<T> slot() {
        return slot;
    }

    T get(R value, Path path) {
        try {
            return (T) getter.apply(value);
        } catch (RuntimeException e) {
            throw Encoding.fail(path, "the getter failed: " + Messages.describe(e));
        }
    }

    @Override
    public String toString() {
        return "Field[" + Messages.excerpt(name) + "]";
    }

    record Optionally<V>(JsonCodec<V> codec) implements Slot<Optional<V>> {
        public Optional<V> missing(Path path, Decoding decoding) {
            return Optional.empty();
        }

        public Optional<V> present(JsonValue value, Path path, Decoding decoding) {
            return value instanceof JsonNull
                    ? Optional.empty()
                    : Optional.ofNullable(codec.decodeAt(value, path, decoding));
        }

        public JsonValue encode(Optional<V> value, Path path, Encoding encoding) {
            if (value == null) {
                throw Encoding.fail(
                        path, "value is null; an optional field needs an Optional, empty or not");
            }

            return value.isEmpty() ? null : codec.encodeAt(value.get(), path, encoding);
        }
    }

    record Required<T>(JsonCodec<T> codec) implements Slot<T> {
        @Override
        public T missing(Path path, Decoding decoding) {
            decoding.report(path, "missing member");
            return null;
        }

        @Override
        public T present(JsonValue value, Path path, Decoding decoding) {
            return codec.decodeAt(value, path, decoding);
        }

        @Override
        public JsonValue encode(T value, Path path, Encoding encoding) {
            return codec.encodeAt(value, path, encoding);
        }
    }

    sealed interface Slot<T> {
        T missing(Path path, Decoding decoding);

        T present(JsonValue value, Path path, Decoding decoding);

        JsonValue encode(T value, Path path, Encoding encoding);
    }

    record WithDefault<T>(JsonCodec<T> codec, T fallback) implements Slot<T> {
        @Override
        public T missing(Path path, Decoding decoding) {
            return fallback;
        }

        @Override
        public T present(JsonValue value, Path path, Decoding decoding) {
            return codec.decodeAt(value, path, decoding);
        }

        @Override
        public JsonValue encode(T value, Path path, Encoding encoding) {
            return codec.encodeAt(value, path, encoding);
        }
    }
}
