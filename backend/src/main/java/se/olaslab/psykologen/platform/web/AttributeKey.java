package se.olaslab.psykologen.platform.web;

import java.util.Objects;

/** Nyckel till ett värde som ett filter lägger på anropet. */
public final class AttributeKey<T> {
    private final String name;
    private final Class<T> type;

    private AttributeKey(String name, Class<T> type) {
        this.name = name;
        this.type = type;
    }

    public static <T> AttributeKey<T> of(String name, Class<T> type) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        if (type.isPrimitive()) {
            throw new IllegalArgumentException(
                    "attribute type " + type.getName() + " is primitive; use its wrapper");
        }

        return new AttributeKey<>(name, type);
    }

    public Class<T> type() {
        return type;
    }

    @Override
    public String toString() {
        return "AttributeKey[" + name + ": " + type.getName() + "]";
    }
}
