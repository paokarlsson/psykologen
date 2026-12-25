package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.Json;
import se.olaslab.psykologen.platform.json.JsonLimits;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Översätter mellan JSON och en Java-typ, åt båda hållen. */
public abstract class JsonCodec<T> {
    JsonCodec() {}

    abstract T decodeAt(JsonValue value, Path path, Decoding decoding);

    abstract JsonValue encodeAt(T value, Path path, Encoding encoding);

    public final T decode(JsonValue json) {
        Objects.requireNonNull(json, "json");
        Decoding decoding = new Decoding();
        var decodeAt = decodeAt(json, Path.ROOT, decoding);
        if (decoding.count() > 0) {
            throw new JsonMappingException(decoding.problems(), decoding.count());
        }

        return decodeAt;
    }

    public final JsonValue encode(T value) {
        return encodeAt(value, Path.ROOT, new Encoding());
    }

    public final T read(String text) {
        return decode(Json.parse(text, JsonLimits.DEFAULT));
    }

    public final String write(T value) {
        return Json.write(encode(value));
    }

    public final String writePretty(T value) {
        return Json.writePretty(encode(value));
    }

    public final <R> JsonCodec<R> map(
            Function<? super T, ? extends R> to, Function<? super R, ? extends T> from) {
        return new MappedCodec<>(this, to, from);
    }

    public static <R, T> Field<R, T> field(
            String name, JsonCodec<T> codec, Function<? super R, ? extends T> getter) {
        return new Field<>(
                name, new Field.Required<>(Objects.requireNonNull(codec, "codec")), getter);
    }

    public static <R, T> Field<R, Optional<T>> optionalField(
            String name, JsonCodec<T> codec, Function<? super R, Optional<T>> getter) {
        return new Field<>(
                name, new Field.Optionally<>(Objects.requireNonNull(codec, "codec")), getter);
    }

    public static <R> ObjectCodec<R> object(
            List<? extends Field<R, ?>> values,
            Function<? super FieldValues<R>, ? extends R> constructor) {
        return new ObjectCodec<>(values, constructor, false);
    }

    public static <R, A> ObjectCodec<R> object(
            Constructors.Of1<A, R> constructor, Field<R, A> field) {
        Objects.requireNonNull(constructor, "constructor");
        return object(List.of(field), fieldValues -> constructor.create(fieldValues.get(field)));
    }

    public static <R, A, B> ObjectCodec<R> object(
            Constructors.Of2<A, B, R> constructor, Field<R, A> field, Field<R, B> field2) {
        Objects.requireNonNull(constructor, "constructor");
        return object(
                List.of(field, field2),
                fieldValues -> constructor.create(fieldValues.get(field), fieldValues.get(field2)));
    }

    public static <R, A, B, C> ObjectCodec<R> object(
            Constructors.Of3<A, B, C, R> constructor,
            Field<R, A> field,
            Field<R, B> field2,
            Field<R, C> field3) {
        Objects.requireNonNull(constructor, "constructor");
        return object(
                List.of(field, field2, field3),
                fieldValues ->
                        constructor.create(
                                fieldValues.get(field),
                                fieldValues.get(field2),
                                fieldValues.get(field3)));
    }

    public static <R, A, B, C, D> ObjectCodec<R> object(
            Constructors.Of4<A, B, C, D, R> constructor,
            Field<R, A> field,
            Field<R, B> field2,
            Field<R, C> field3,
            Field<R, D> field4) {
        Objects.requireNonNull(constructor, "constructor");
        return object(
                List.of(field, field2, field3, field4),
                fieldValues ->
                        constructor.create(
                                fieldValues.get(field),
                                fieldValues.get(field2),
                                fieldValues.get(field3),
                                fieldValues.get(field4)));
    }

    public static <R, A, B, C, D, E, F, G> ObjectCodec<R> object(
            Constructors.Of7<A, B, C, D, E, F, G, R> constructor,
            Field<R, A> field,
            Field<R, B> field2,
            Field<R, C> field3,
            Field<R, D> field4,
            Field<R, E> field5,
            Field<R, F> field6,
            Field<R, G> field7) {
        Objects.requireNonNull(constructor, "constructor");
        return object(
                List.of(field, field2, field3, field4, field5, field6, field7),
                fieldValues ->
                        constructor.create(
                                fieldValues.get(field),
                                fieldValues.get(field2),
                                fieldValues.get(field3),
                                fieldValues.get(field4),
                                fieldValues.get(field5),
                                fieldValues.get(field6),
                                fieldValues.get(field7)));
    }

    public static <R, A, B, C, D, E, F, G, H> ObjectCodec<R> object(
            Constructors.Of8<A, B, C, D, E, F, G, H, R> constructor,
            Field<R, A> field,
            Field<R, B> field2,
            Field<R, C> field3,
            Field<R, D> field4,
            Field<R, E> field5,
            Field<R, F> field6,
            Field<R, G> field7,
            Field<R, H> field8) {
        Objects.requireNonNull(constructor, "constructor");
        return object(
                List.of(field, field2, field3, field4, field5, field6, field7, field8),
                fieldValues ->
                        constructor.create(
                                fieldValues.get(field),
                                fieldValues.get(field2),
                                fieldValues.get(field3),
                                fieldValues.get(field4),
                                fieldValues.get(field5),
                                fieldValues.get(field6),
                                fieldValues.get(field7),
                                fieldValues.get(field8)));
    }

    public static <R, A, B, C, D, E, F, G, H, I, J, K, L, M> ObjectCodec<R> object(
            Constructors.Of13<A, B, C, D, E, F, G, H, I, J, K, L, M, R> constructor,
            Field<R, A> field,
            Field<R, B> field2,
            Field<R, C> field3,
            Field<R, D> field4,
            Field<R, E> field5,
            Field<R, F> field6,
            Field<R, G> field7,
            Field<R, H> field8,
            Field<R, I> field9,
            Field<R, J> field10,
            Field<R, K> field11,
            Field<R, L> field12,
            Field<R, M> field13) {
        Objects.requireNonNull(constructor, "constructor");
        return object(
                List.of(
                        field, field2, field3, field4, field5, field6, field7, field8, field9,
                        field10, field11, field12, field13),
                fieldValues ->
                        constructor.create(
                                fieldValues.get(field),
                                fieldValues.get(field2),
                                fieldValues.get(field3),
                                fieldValues.get(field4),
                                fieldValues.get(field5),
                                fieldValues.get(field6),
                                fieldValues.get(field7),
                                fieldValues.get(field8),
                                fieldValues.get(field9),
                                fieldValues.get(field10),
                                fieldValues.get(field11),
                                fieldValues.get(field12),
                                fieldValues.get(field13)));
    }
}
