package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.Objects;
import java.util.function.Function;

/** En codec som översätts vidare till en annan typ. */
final class MappedCodec<T, R> extends JsonCodec<R> {
    private final JsonCodec<T> inner;
    private final Function<? super T, ? extends R> to;
    private final Function<? super R, ? extends T> from;

    MappedCodec(
            JsonCodec<T> inner,
            Function<? super T, ? extends R> to,
            Function<? super R, ? extends T> from) {
        this.inner = inner;
        this.to = Objects.requireNonNull(to, "to");
        this.from = Objects.requireNonNull(from, "from");
    }

    @Override
    R decodeAt(JsonValue value, Path path, Decoding decoding) {
        int count = decoding.count();
        var decodeAt = inner.decodeAt(value, path, decoding);
        if (decoding.count() != count) {
            return null;
        }

        try {
            return (R) to.apply(decodeAt);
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

        Object mapped;
        try {
            mapped = from.apply(value);
        } catch (RuntimeException e) {
            throw Encoding.fail(path, "the mapping failed: " + Messages.describe(e));
        }

        return inner.encodeAt((T) mapped, path, encoding);
    }
}
