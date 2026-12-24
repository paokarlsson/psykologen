package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonBoolean;
import se.olaslab.psykologen.platform.json.JsonNumber;
import se.olaslab.psykologen.platform.json.JsonString;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Färdiga codecs för strängar, tal, listor och mappar. */
public final class JsonCodecs {
    private static final JsonNumber ZERO = JsonNumber.of(0L);
    public static final JsonCodec<String> STRING =
            new ScalarCodec<>(
                    value ->
                            value instanceof JsonString jsonString
                                    ? jsonString.value()
                                    : reject(Messages.expected("string", value)),
                    text -> {
                        try {
                            return JsonString.of(text);
                        } catch (IllegalArgumentException e) {
                            throw new ScalarCodec.Rejected(
                                    "the string has no JSON form: " + Messages.describe(e));
                        }
                    });
    public static final JsonCodec<Boolean> BOOLEAN =
            new ScalarCodec<>(
                    value ->
                            value instanceof JsonBoolean jsonBoolean
                                    ? jsonBoolean.value()
                                    : reject(Messages.expected("boolean", value)),
                    JsonBoolean::of);
    public static final JsonCodec<Integer> INT =
            new ScalarCodec<>(
                    value -> {
                        JsonNumber jsonNumber = number(value, "int");

                        try {
                            return jsonNumber.intValueExact();
                        } catch (ArithmeticException e) {
                            throw notExact(jsonNumber, "int");
                        }
                    },
                    JsonNumber::of);
    public static final JsonCodec<Long> LONG =
            new ScalarCodec<>(
                    value -> {
                        JsonNumber jsonNumber = number(value, "long");

                        try {
                            return jsonNumber.longValueExact();
                        } catch (ArithmeticException e) {
                            throw notExact(jsonNumber, "long");
                        }
                    },
                    JsonNumber::of);
    public static final JsonCodec<Double> DOUBLE =
            new ScalarCodec<>(
                    value -> {
                        JsonNumber jsonNumber = number(value, "double");
                        double doubleValue = jsonNumber.doubleValue();
                        if (Double.isInfinite(doubleValue)) {
                            throw new ScalarCodec.Rejected(
                                    "expected double but found "
                                            + Messages.number(jsonNumber)
                                            + " (outside the range of double)");
                        }

                        if (doubleValue == 0.0 && !ZERO.equals(jsonNumber)) {
                            throw new ScalarCodec.Rejected(
                                    "expected double but found "
                                            + Messages.number(jsonNumber)
                                            + " (too small for double; it would be 0)");
                        }

                        return doubleValue;
                    },
                    number -> {
                        if (!Double.isFinite(number)) {
                            throw new ScalarCodec.Rejected(
                                    number + " is not a JSON number (RFC 8259 section 6)");
                        }

                        return JsonNumber.of(number);
                    });

    private JsonCodecs() {}

    public static <E> JsonCodec<List<E>> list(JsonCodec<E> element) {
        return new ListCodec<>(Objects.requireNonNull(element, "element"));
    }

    public static <V> JsonCodec<Map<String, V>> map(JsonCodec<V> value) {
        return new MapCodec<>(Objects.requireNonNull(value, "value"));
    }

    public static <T> JsonCodec<T> nullable(JsonCodec<T> inner) {
        return new NullableCodec<>(Objects.requireNonNull(inner, "inner"));
    }

    private static <T> T reject(String message) throws ScalarCodec.Rejected {
        throw new ScalarCodec.Rejected(message);
    }

    private static JsonNumber number(JsonValue value, String type) throws ScalarCodec.Rejected {
        if (value instanceof JsonNumber jsonNumber) {
            return jsonNumber;
        }

        throw new ScalarCodec.Rejected(Messages.expected(type, value));
    }

    private static ScalarCodec.Rejected notExact(JsonNumber jsonNumber, String type) {
        return new ScalarCodec.Rejected(
                "expected "
                        + type
                        + " but found "
                        + Messages.number(jsonNumber)
                        + (isInteger(jsonNumber)
                                ? " (outside the range of " + type + ")"
                                : " (not an integer)"));
    }

    private static boolean isInteger(JsonNumber jsonNumber) {
        try {
            BigDecimal bigDecimalValue = jsonNumber.bigDecimalValue();
            return bigDecimalValue.signum() == 0
                    || bigDecimalValue.scale() <= 0
                    || bigDecimalValue.stripTrailingZeros().scale() <= 0;
        } catch (ArithmeticException e) {
            String text = jsonNumber.text();
            int exponentStart = Math.max(text.indexOf('e'), text.indexOf('E'));
            return text.charAt(exponentStart + 1) != '-';
        }
    }
}
