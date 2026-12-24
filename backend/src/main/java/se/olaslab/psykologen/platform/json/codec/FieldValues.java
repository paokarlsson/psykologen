package se.olaslab.psykologen.platform.json.codec;

import java.util.IdentityHashMap;
import java.util.Objects;

/** De inlästa fälten, som konstruktorn hämtar sina argument ur. */
public final class FieldValues<R> {
    private final IdentityHashMap<Field<R, ?>, Integer> index;
    private final Object[] values;

    FieldValues(IdentityHashMap<Field<R, ?>, Integer> index, Object[] values) {
        this.index = index;
        this.values = values;
    }

    public <T> T get(Field<R, T> field) {
        Integer position = index.get(Objects.requireNonNull(field, "field"));
        if (position == null) {
            throw new NotAField(field);
        }

        return (T) values[position];
    }

    static final class NotAField extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        NotAField(Field<?, ?> field) {
            super(field + " is not one of the fields of this object codec");
        }
    }
}
