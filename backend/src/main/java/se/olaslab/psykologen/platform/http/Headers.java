package se.olaslab.psykologen.platform.http;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Huvuden i den ordning de skrevs. Namnen jämförs utan hänsyn till stora och små bokstäver. */
public final class Headers {
    public static final Headers EMPTY = new Headers(List.of());
    private final List<Field> fields;

    private Headers(List<Field> fields) {
        this.fields = fields;
    }

    public static Headers of(String... namesAndValues) {
        if (namesAndValues.length % 2 != 0) {
            throw new IllegalArgumentException(
                    "names and values must come in pairs, got "
                            + namesAndValues.length
                            + " strings");
        }

        List<Field> fields = new ArrayList<>(namesAndValues.length / 2);

        for (int i = 0; i < namesAndValues.length; i += 2) {
            fields.add(new Field(namesAndValues[i], namesAndValues[i + 1]));
        }

        return new Headers(List.copyOf(fields));
    }

    public static Headers of(List<Field> fields) {
        return new Headers(List.copyOf(fields));
    }

    public Headers with(String name, String value) {
        List<Field> fields = new ArrayList<>(this.fields.size() + 1);
        fields.addAll(this.fields);
        fields.add(new Field(name, value));
        return new Headers(List.copyOf(fields));
    }

    public Optional<String> first(String name) {
        for (Field field : fields) {
            if (field.name().equalsIgnoreCase(name)) {
                return Optional.of(field.value());
            }
        }

        return Optional.empty();
    }

    public List<String> all(String name) {
        List<String> values = new ArrayList<>();

        for (Field field : fields) {
            if (field.name().equalsIgnoreCase(name)) {
                values.add(field.value());
            }
        }

        return List.copyOf(values);
    }

    public boolean contains(String name) {
        return first(name).isPresent();
    }

    public List<Field> fields() {
        return fields;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Headers headers && headers.fields.equals(fields);
    }

    @Override
    public int hashCode() {
        return fields.hashCode();
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder("Headers[");

        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                out.append(", ");
            }

            out.append(fields.get(i).name())
                    .append(": ")
                    .append(Syntax.escape(fields.get(i).value()));
        }

        return out.append(']').toString();
    }

    public record Field(String name, String value) {
        public Field(String name, String value) {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(value, "value");
            if (!Syntax.isToken(name)) {
                throw new IllegalArgumentException(
                        "header name is not a token (RFC 9110 5.6.2): \""
                                + Syntax.escape(name)
                                + "\"");
            }

            for (int i = 0; i < value.length(); i++) {
                if (!Syntax.isFieldValueChar(value.charAt(i))) {
                    throw new IllegalArgumentException(
                            "header "
                                    + name
                                    + ": value holds a character that is not allowed (RFC 9110"
                                    + " 5.5): \""
                                    + Syntax.escape(value)
                                    + "\"");
                }
            }

            if (!value.isEmpty()
                    && (Syntax.isWhitespace(value.charAt(0))
                            || Syntax.isWhitespace(value.charAt(value.length() - 1)))) {
                throw new IllegalArgumentException(
                        "header "
                                + name
                                + ": value has leading or trailing whitespace (RFC 9110 5.5)");
            }

            this.name = name;
            this.value = value;
        }
    }
}
