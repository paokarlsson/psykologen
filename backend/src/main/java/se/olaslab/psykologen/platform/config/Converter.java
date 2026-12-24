package se.olaslab.psykologen.platform.config;

import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Function;

/** Översätter ett värde från text till en annan typ. */
public record Converter<T>(String type, Function<String, ? extends T> parse) {
    public static final Converter<Boolean> BOOLEAN =
            new Converter<>("boolean", Converter::parseBoolean);
    public static final Converter<Path> PATH =
            new Converter<>("Path", text -> Path.of(text.strip()));

    public Converter {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(parse, "parse");
        if (type.isBlank()) {
            throw new IllegalArgumentException("a converter's type name must not be blank");
        }
    }

    public T convert(String text) {
        T result = parse.apply(text);
        if (result == null) {
            throw new IllegalArgumentException("the converter returned null");
        }

        return result;
    }

    private static Boolean parseBoolean(String text) {
        String stripped = text.strip();
        if (stripped.equalsIgnoreCase("true")) {
            return Boolean.TRUE;
        }

        if (stripped.equalsIgnoreCase("false")) {
            return Boolean.FALSE;
        }

        throw new IllegalArgumentException("not true or false");
    }
}
