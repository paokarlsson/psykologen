package se.olaslab.psykologen.platform.web;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** En medietyp som {@code application/json; charset=utf-8}. */
public record MediaType(String type, String subtype, Map<String, String> parameters) {
    public static final MediaType APPLICATION_JSON = of("application", "json");
    public static final MediaType ALL = of("*", "*");

    public MediaType(String type, String subtype, Map<String, String> parameters) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(subtype, "subtype");
        Objects.requireNonNull(parameters, "parameters");
        if (!MediaTypeParser.isToken(type) || !MediaTypeParser.isToken(subtype)) {
            throw new IllegalArgumentException(
                    "the type and the subtype must be tokens (RFC 9110 5.6.2): "
                            + Text.quote(type)
                            + "/"
                            + Text.quote(subtype));
        }

        type = type.toLowerCase(Locale.ROOT);
        subtype = subtype.toLowerCase(Locale.ROOT);
        if (type.equals("*") && !subtype.equals("*")) {
            throw new IllegalArgumentException(
                    "a wildcard type needs a wildcard subtype (*/*), not */"
                            + Text.escape(subtype, 40));
        }

        if (parameters.size() > 64) {
            throw new IllegalArgumentException("more than 64 parameters");
        }

        LinkedHashMap<String, String> map = new LinkedHashMap<>();

        for (var entry : parameters.entrySet()) {
            String key = Objects.requireNonNull(entry.getKey(), "parameter name");
            String value = Objects.requireNonNull(entry.getValue(), "parameter value");
            if (!MediaTypeParser.isToken(key)) {
                throw new IllegalArgumentException(
                        "parameter name " + Text.quote(key) + " is not a token");
            }

            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c < ' ' && c != '\t' || c > '~') {
                    throw new IllegalArgumentException(
                            "parameter "
                                    + Text.quote(key)
                                    + ": the value must be printable ASCII, spaces or tabs");
                }
            }

            key = key.toLowerCase(Locale.ROOT);
            if (map.put(key, key.equals("charset") ? value.toLowerCase(Locale.ROOT) : value)
                    != null) {
                throw new IllegalArgumentException("parameter " + Text.quote(key) + " given twice");
            }
        }

        parameters = Collections.unmodifiableMap(map);
        this.type = type;
        this.subtype = subtype;
        this.parameters = parameters;
    }

    public static MediaType parse(String text) {
        return MediaTypeParser.parse(Objects.requireNonNull(text, "text"), false).mediaType();
    }

    public static MediaType of(String type, String subtype) {
        return new MediaType(type, subtype, Map.of());
    }

    public boolean includes(MediaType other) {
        Objects.requireNonNull(other, "other");
        if (!type.equals("*") && !type.equals(other.type)) {
            return false;
        }

        if (!subtype.equals("*") && !subtype.equals(other.subtype)) {
            return false;
        }

        for (var entry : parameters.entrySet()) {
            String parameter = other.parameters.get(entry.getKey());
            if ((parameter != null
                            || !(entry.getKey()).equals("charset")
                            || !(entry.getValue()).equals("utf-8")
                            || !other.isJson())
                    && !(entry.getValue()).equals(parameter)) {
                return false;
            }
        }

        return true;
    }

    public boolean isJson() {
        return type.equals("application")
                && (subtype.equals("json") || subtype.length() > 5 && subtype.endsWith("+json"));
    }

    public boolean isWildcard() {
        return type.equals("*") || subtype.equals("*");
    }

    public Optional<String> charset() {
        return Optional.ofNullable(parameters.get("charset"));
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder(type).append('/').append(subtype);

        for (var entry : parameters.entrySet()) {
            out.append(';').append(entry.getKey()).append('=');
            String value = entry.getValue();
            if (MediaTypeParser.isToken(value)) {
                out.append(value);
            } else {
                out.append('"');

                for (int i = 0; i < value.length(); i++) {
                    char c = value.charAt(i);
                    if (c == '"' || c == '\\') {
                        out.append('\\');
                    }

                    out.append(c);
                }

                out.append('"');
            }
        }

        return out.toString();
    }
}
