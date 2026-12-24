package se.olaslab.psykologen.platform.web;

import java.util.LinkedHashMap;
import java.util.Locale;

/** Tolkar medietyper enligt RFC 9110, avsnitt 8.3.1 och 12.5.1. */
final class MediaTypeParser {
    static final int MAX_LENGTH = 1024;
    static final int MAX_PARAMETERS = 64;
    private final String text;
    private final boolean accept;
    private int pos;

    private MediaTypeParser(String text, boolean accept) {
        this.text = text;
        this.accept = accept;
    }

    static Parsed parse(String value, boolean accept) {
        return new MediaTypeParser(value, accept).parse();
    }

    private Parsed parse() {
        if (this.text.length() > MAX_LENGTH) {
            throw fail("longer than 1024 characters");
        }

        int i = 0;

        while (true) {
            if (i < this.text.length()) {
                char c = this.text.charAt(i);
                if (c > 127) {
                    throw fail("non-ASCII character at index " + i);
                }

                if ((c >= ' ' || c == '\t') && c != 127) {
                    i++;
                    continue;
                }

                throw fail("control character at index " + i);
            }

            if (this.text.isEmpty()) {
                throw fail("empty");
            }

            String type = token().toLowerCase(Locale.ROOT);
            if (type.isEmpty()) {
                throw fail("missing type");
            }

            if (this.pos == this.text.length()) {
                throw fail("missing '/' and subtype");
            }

            if (this.text.charAt(this.pos) != '/') {
                throw fail("expected '/' after the type at index " + this.pos);
            }

            this.pos++;
            String subtype = token().toLowerCase(Locale.ROOT);
            if (subtype.isEmpty()) {
                throw fail("missing subtype");
            }

            if (type.equals("*") && !subtype.equals("*")) {
                throw fail("a wildcard type needs a wildcard subtype (*/*)");
            }

            LinkedHashMap<String, String> parameters = new LinkedHashMap<>();
            int qvalue = -1;
            int parameterCount = 0;

            while (true) {
                int start = this.pos;
                skipWhitespace();
                if (this.pos == this.text.length()) {
                    if (this.pos != start) {
                        throw fail("whitespace at the end");
                    }

                    return new Parsed(
                            new MediaType(type, subtype, parameters), qvalue < 0 ? 1000 : qvalue);
                }

                if (this.text.charAt(this.pos) != ';') {
                    throw fail("expected ';' at index " + this.pos);
                }

                this.pos++;
                skipWhitespace();
                if (++parameterCount > MAX_PARAMETERS) {
                    throw fail("more than 64 parameters");
                }

                String name = token().toLowerCase(Locale.ROOT);
                if (name.isEmpty()) {
                    throw fail("empty parameter at index " + this.pos);
                }

                boolean afterWeight = accept && qvalue >= 0;
                if (this.pos != this.text.length() && this.text.charAt(this.pos) == '=') {
                    this.pos++;
                    boolean quoted =
                            this.pos < this.text.length() && this.text.charAt(this.pos) == '"';
                    String value = quoted ? quotedString() : token();
                    if (!quoted && value.isEmpty()) {
                        throw fail("parameter " + Text.quote(name) + " without a value");
                    }

                    if (!afterWeight) {
                        if (accept && name.equals("q")) {
                            if (quoted) {
                                throw fail("the weight q must not be quoted");
                            }

                            qvalue = qvalue(value);
                        } else {
                            if (parameters.containsKey(name)) {
                                throw fail("parameter " + Text.quote(name) + " given twice");
                            }

                            parameters.put(
                                    name,
                                    name.equals("charset")
                                            ? value.toLowerCase(Locale.ROOT)
                                            : value);
                        }
                    }
                } else if (!afterWeight) {
                    throw fail("parameter " + Text.quote(name) + " without '='");
                }
            }
        }
    }

    private String token() {
        int start = this.pos;

        while (this.pos < text.length() && isTchar(text.charAt(this.pos))) {
            this.pos++;
        }

        return text.substring(start, this.pos);
    }

    private String quotedString() {
        int start = pos++;
        StringBuilder out = new StringBuilder();

        while (pos < text.length()) {
            char c = text.charAt(pos++);
            if (c == '"') {
                return out.toString();
            }

            if (c == '\\') {
                if (pos == text.length()) {
                    break;
                }

                c = text.charAt(pos++);
            }

            out.append(c);
        }

        throw fail("unterminated quoted string at index " + start);
    }

    private int qvalue(String weight) {
        boolean valid =
                weight.length() >= 1
                        && weight.length() <= 5
                        && (weight.charAt(0) == '0' || weight.charAt(0) == '1')
                        && (weight.length() == 1 || weight.charAt(1) == '.');
        if (valid) {
            for (int i = 2; i < weight.length(); i++) {
                char c = weight.charAt(i);
                if (c < '0' || c > '9' || weight.charAt(0) == '1' && c != '0') {
                    valid = false;
                    break;
                }
            }
        }

        if (!valid) {
            throw fail(
                    "invalid weight q="
                            + Text.escape(weight, 40)
                            + " (0 to 1 with at most three decimals)");
        }

        int result = (weight.charAt(0) - '0') * 1000;
        int factor = 100;

        for (int j = 2; j < weight.length(); factor /= 10) {
            result += (weight.charAt(j) - '0') * factor;
            j++;
        }

        return result;
    }

    private void skipWhitespace() {
        while (pos < text.length() && (text.charAt(pos) == ' ' || text.charAt(pos) == '\t')) {
            pos++;
        }
    }

    private IllegalArgumentException fail(String reason) {
        return new IllegalArgumentException(
                (accept ? "invalid media range " : "invalid media type ")
                        + Text.quote(this.text)
                        + ": "
                        + reason);
    }

    static boolean isTchar(char c) {
        return c >= 'a' && c <= 'z'
                || c >= 'A' && c <= 'Z'
                || c >= '0' && c <= '9'
                || "!#$%&'*+-.^_`|~".indexOf(c) >= 0;
    }

    static boolean isToken(String text) {
        if (text.isEmpty()) {
            return false;
        }

        for (int i = 0; i < text.length(); i++) {
            if (!isTchar(text.charAt(i))) {
                return false;
            }
        }

        return true;
    }

    record Parsed(MediaType mediaType, int quality) {}
}
