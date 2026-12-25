package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonObject;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/** Codec för en klass eller record med namngivna fält. */
public final class ObjectCodec<R> extends JsonCodec<R> {
    private final List<Field<R, ?>> fields;
    private final Map<String, Integer> byName;
    private final IdentityHashMap<Field<R, ?>, Integer> byField;
    private final Function<? super FieldValues<R>, ? extends R> constructor;
    private final boolean ignoreUnknown;
    private final String unknownMessage;

    ObjectCodec(
            List<? extends Field<R, ?>> values,
            Function<? super FieldValues<R>, ? extends R> constructor,
            boolean ignoreUnknown) {
        fields = List.copyOf(values);
        this.constructor = Objects.requireNonNull(constructor, "constructor");
        this.ignoreUnknown = ignoreUnknown;
        byName = HashMap.newHashMap(fields.size());
        byField = new IdentityHashMap<>(fields.size());

        for (int i = 0; i < fields.size(); i++) {
            Field field = fields.get(i);
            if (byName.putIfAbsent(field.name(), i) != null) {
                throw new IllegalArgumentException(
                        "two fields have the member name " + Messages.excerpt(field.name()));
            }

            byField.put(field, i);
        }

        unknownMessage =
                fields.isEmpty()
                        ? "unknown member; the object has no members"
                        : "unknown member; expected one of " + Messages.choices(names());
    }

    public ObjectCodec<R> ignoringUnknown() {
        return new ObjectCodec<>(fields, constructor, true);
    }

    List<String> names() {
        return fields.stream().map(Field::name).toList();
    }

    @Override
    R decodeAt(JsonValue value, Path path, Decoding decoding) {
        if (value instanceof JsonObject object) {
            return decodeObject(object, path, decoding);
        }

        decoding.report(path, Messages.expected("object", value));
        return null;
    }

    R decodeObject(JsonObject object, Path path, Decoding decoding) {
        if (!decoding.enter(path)) {
            return null;
        }

        int count = decoding.count();
        int length = fields.size();
        Object[] values = new Object[length];
        boolean[] present = new boolean[length];

        for (var entry : object.members().entrySet()) {
            String key = entry.getKey();
            Integer position = byName.get(key);
            if (position == null) {
                if (!ignoreUnknown) {
                    decoding.report(path.key(key), unknownMessage);
                }
            } else {
                present[position] = true;
                values[position] =
                        fields.get(position)
                                .slot()
                                .present(entry.getValue(), path.member(key), decoding);
            }
        }

        for (int i = 0; i < length; i++) {
            if (!present[i]) {
                Field field = fields.get(i);
                values[i] = field.slot().missing(path.member(field.name()), decoding);
            }
        }

        decoding.exit();
        if (decoding.count() != count) {
            return null;
        }

        try {
            return (R) constructor.apply(new FieldValues<>(byField, values));
        } catch (FieldValues.NotAField e) {
            throw e;
        } catch (RuntimeException e) {
            decoding.report(path, Messages.rejected(e));
            return null;
        }
    }

    @Override
    JsonValue encodeAt(R value, Path path, Encoding encoding) {
        if (value == null) {
            throw Encoding.nullValue(path);
        }

        encoding.enter(path);
        JsonObject.Builder builder = JsonObject.builder();

        for (Field field : fields) {
            JsonValue encoded = encodeField(field, value, path.member(field.name()), encoding);
            if (encoded != null) {
                builder.put(field.name(), encoded);
            }
        }

        encoding.exit();
        return builder.build();
    }

    private static <R, T> JsonValue encodeField(
            Field<R, T> field, R value, Path path, Encoding encoding) {
        return field.slot().encode(field.get(value, path), path, encoding);
    }
}
