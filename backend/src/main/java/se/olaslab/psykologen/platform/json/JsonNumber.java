package se.olaslab.psykologen.platform.json;

import java.math.BigDecimal;
import java.math.BigInteger;

/** Ett tal med exakt den text det skrevs med. 1.0 och 1 är lika. */
public final class JsonNumber implements JsonValue {
    private static final BigInteger LONG_DIGITS = BigInteger.valueOf(19L);
    private final String text;
    private final int hash;

    JsonNumber(String text) {
        this.text = text;
        hash = canonical(text).hashCode();
    }

    public static JsonNumber of(long number) {
        return new JsonNumber(Long.toString(number));
    }

    public static JsonNumber of(double number) {
        if (!Double.isFinite(number)) {
            throw new IllegalArgumentException(
                    "JSON has no number " + number + " (RFC 8259 section 6)");
        }

        return new JsonNumber(Double.toString(number));
    }

    public String text() {
        return text;
    }

    public int intValueExact() {
        long value = longValueExact("int");
        if (value >= -2147483648L && value <= 2147483647L) {
            return (int) value;
        }

        throw outOfRange("int");
    }

    public long longValueExact() {
        return longValueExact("long");
    }

    private long longValueExact(String type) {
        Canonical canonical = integerCanonical(type);
        if (canonical.signum() == 0) {
            return 0L;
        }

        if (canonical.integerDigits().compareTo(LONG_DIGITS) > 0) {
            throw outOfRange(type);
        }

        BigInteger value = canonical.toBigInteger();
        if (value.bitLength() > 63) {
            throw outOfRange(type);
        }

        return value.longValue();
    }

    public BigDecimal bigDecimalValue() {
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            ArithmeticException arithmeticException =
                    new ArithmeticException(
                            "number "
                                    + Text.excerpt(text)
                                    + " has an exponent outside the range of BigDecimal");
            arithmeticException.initCause(e);
            throw arithmeticException;
        }
    }

    public double doubleValue() {
        return Double.parseDouble(text);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof JsonNumber jsonNumber
                && hash == jsonNumber.hash
                && canonical(text).equals(canonical(jsonNumber.text));
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return text;
    }

    private Canonical integerCanonical(String type) {
        Canonical canonical = canonical(this.text);
        if (canonical.exponent().signum() < 0) {
            throw new ArithmeticException(
                    "number " + Text.excerpt(this.text) + " has a fractional part, not an " + type);
        }

        return canonical;
    }

    private ArithmeticException outOfRange(String type) {
        return new ArithmeticException(
                "number " + Text.excerpt(this.text) + " is outside the range of " + type);
    }

    private static Canonical canonical(String text) {
        int length = text.length();
        int pos = 0;
        boolean negative = text.charAt(0) == '-';
        if (negative) {
            pos++;
        }

        int integerStart = pos;

        while (pos < length && isDigit(text.charAt(pos))) {
            pos++;
        }

        StringBuilder digits = new StringBuilder(length).append(text, integerStart, pos);
        int decimals = 0;
        if (pos < length && text.charAt(pos) == '.') {
            int decimalsStart = ++pos;

            while (pos < length && isDigit(text.charAt(pos))) {
                pos++;
            }

            decimals = pos - decimalsStart;
            digits.append(text, decimalsStart, pos);
        }

        BigInteger exponent = BigInteger.ZERO;
        if (pos < length) {
            exponent = new BigInteger(text.substring(pos + 1));
        }

        int leadingZeros = 0;

        while (leadingZeros < digits.length() && digits.charAt(leadingZeros) == '0') {
            leadingZeros++;
        }

        if (leadingZeros == digits.length()) {
            return new Canonical(0, "", BigInteger.ZERO);
        }

        int end = digits.length();

        while (digits.charAt(end - 1) == '0') {
            end--;
        }

        int trailingZeros = digits.length() - end;
        return new Canonical(
                negative ? -1 : 1,
                digits.substring(leadingZeros, end),
                exponent.subtract(BigInteger.valueOf(decimals))
                        .add(BigInteger.valueOf(trailingZeros)));
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private record Canonical(int signum, String digits, BigInteger exponent) {
        BigInteger integerDigits() {
            return exponent.add(BigInteger.valueOf(digits.length()));
        }

        BigInteger toBigInteger() {
            BigInteger absolute =
                    new BigInteger(digits).multiply(BigInteger.TEN.pow(exponent.intValueExact()));
            return signum < 0 ? absolute.negate() : absolute;
        }
    }
}
