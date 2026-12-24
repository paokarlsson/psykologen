package se.olaslab.psykologen.platform.json;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

/** Läser ett JSON-dokument enligt RFC 8259. */
final class Parser {
    private static final JsonNumber[] DIGITS = new JsonNumber[10];
    private final Input input;
    private final JsonLimits limits;
    private final HashMap<String, String> names = new HashMap<>();
    private int c;
    private long line = 1L;
    private long column = 1L;
    private long offset;
    private int previous = -1;

    private Parser(Input input, JsonLimits limits) {
        this.input = input;
        this.limits = limits;
    }

    static JsonValue parse(Input input, JsonLimits limits) {
        return new Parser(input, limits).document();
    }

    private JsonValue document() {
        c = read();
        if (c == 65279) {
            c = read();
        }

        skipWhitespace();
        if (c == -1) {
            throw fail(
                    "expected a JSON value but the input is empty or only whitespace (RFC 8259"
                            + " section 2)");
        }

        JsonValue value = value();
        skipWhitespace();
        if (c == -1) {
            return value;
        }

        throw fail(
                "expected the end of the input after the top-level value but found "
                        + Text.found(c)
                        + " (RFC 8259 section 2: a document is one value)");
    }

    /** Läser ett värde utan rekursion; frames är de arrayer och objekt som är öppna just nu. */
    private JsonValue value() {
        List<Frame> frames = new ArrayList<>();

        while (true) {
            JsonValue value = scalarOrOpen(frames);
            while (value != null) {
                if (frames.isEmpty()) {
                    return value;
                }

                value = addTo(frames, value);
            }
        }
    }

    /** Ett färdigt värde, eller null när en array eller ett objekt öppnades och har innehåll. */
    private JsonValue scalarOrOpen(List<Frame> frames) {
        return switch (c) {
            case '"' -> new JsonString(string());
            case '-', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9' -> number();
            case 'f' -> literal("false", JsonBoolean.FALSE);
            case 'n' -> literal("null", JsonNull.INSTANCE);
            case 't' -> literal("true", JsonBoolean.TRUE);
            case '[' -> {
                checkDepth(frames);
                advance();
                skipWhitespace();
                if (c != ']') {
                    frames.add(new ArrayFrame());
                    yield null;
                }

                advance();
                yield JsonArray.of();
            }
            case '{' -> {
                checkDepth(frames);
                advance();
                skipWhitespace();
                if (c != '}') {
                    ObjectFrame objectFrame = new ObjectFrame();
                    frames.add(objectFrame);
                    memberName(objectFrame);
                    yield null;
                }

                advance();
                yield JsonObject.of();
            }
            default ->
                    throw fail(
                            "expected a value but found "
                                    + Text.found(c)
                                    + " (RFC 8259 section 3)");
        };
    }

    /** Lägger värdet i den innersta behållaren. Ger behållaren om den stängs, annars null. */
    private JsonValue addTo(List<Frame> frames, JsonValue value) {
        Frame frame = frames.getLast();
        switch (frame) {
            case ArrayFrame array -> array.values.add(value);
            case ObjectFrame object -> object.members.put(object.name, value);
        }

        skipWhitespace();
        char closing = frame instanceof ArrayFrame ? ']' : '}';
        if (c == ',') {
            advance();
            skipWhitespace();
            if (frame.size() >= limits.maxEntries()) {
                throw fail(
                        "more than maxEntries ("
                                + limits.maxEntries()
                                + ") "
                                + (frame instanceof ArrayFrame
                                        ? "elements in an array"
                                        : "members in an object"));
            }

            if (frame instanceof ObjectFrame object) {
                memberName(object);
            }

            return null;
        }

        if (c != closing) {
            throw fail(
                    "expected ',' or '"
                            + closing
                            + "' but found "
                            + Text.found(c)
                            + " (RFC 8259 section "
                            + (closing == ']' ? "5" : "4")
                            + ")");
        }

        advance();
        frames.removeLast();
        return switch (frame) {
            case ArrayFrame array -> JsonArray.parsed(array.values);
            case ObjectFrame object -> JsonObject.parsed(object.members);
        };
    }

    private void checkDepth(List<Frame> frames) {
        if (frames.size() >= limits.maxDepth()) {
            throw fail("nesting deeper than maxDepth (" + limits.maxDepth() + ")");
        }
    }

    private void memberName(ObjectFrame objectFrame) {
        if (c != '"') {
            throw fail(
                    "expected a member name (a string) but found "
                            + Text.found(c)
                            + " (RFC 8259 section 4)");
        }

        Position position = position();
        String name = string();
        String putIfAbsent = names.putIfAbsent(name, name);
        if (putIfAbsent != null) {
            name = putIfAbsent;
        }

        if (objectFrame.members.containsKey(name)) {
            throw position.fail(
                    "duplicate member name "
                            + Text.excerpt(name)
                            + " (RFC 8259 section 4 leaves duplicates open; this parser rejects"
                            + " them)");
        }

        objectFrame.name = name;
        skipWhitespace();
        if (c != ':') {
            throw fail(
                    "expected ':' after the member name but found "
                            + Text.found(c)
                            + " (RFC 8259 section 4)");
        }

        advance();
        skipWhitespace();
    }

    private JsonValue literal(String text, JsonValue value) {
        for (int i = 0; i < text.length(); i++) {
            if (c != text.charAt(i)) {
                throw fail(
                        "expected '"
                                + text
                                + "' but found "
                                + Text.found(c)
                                + " (RFC 8259 section 3)");
            }

            advance();
        }

        return value;
    }

    private String string() {
        Position start = position();
        advance();
        StringBuilder out = new StringBuilder();
        int high = -1;
        boolean highEscaped = false;
        Position highPosition = null;

        while (this.c != -1) {
            if (this.c == '"') {
                if (high >= 0) {
                    throw highPosition.fail(unpaired(high));
                }

                advance();
                return out.toString();
            }

            if (this.c < ' ') {
                throw fail(
                        "unescaped control character "
                                + Text.codePoint(this.c)
                                + " in a string (RFC 8259 section 7: escape it, e.g. \\n"
                                + " or \\u001f)");
            }

            Position charPosition = position();
            boolean escaped = this.c == '\\';
            int unit;
            if (escaped) {
                advance();

                unit =
                        switch (this.c) {
                            case '"', '/', '\\' -> this.c;
                            case 'b' -> '\b';
                            case 'f' -> '\f';
                            case 'n' -> '\n';
                            case 'r' -> '\r';
                            case 't' -> '\t';
                            case 'u' -> hex4();
                            default ->
                                    throw fail(
                                            "invalid escape: '\\' followed by "
                                                    + Text.found(this.c)
                                                    + " (RFC 8259 section 7 allows \\\" \\\\ \\/"
                                                    + " \\b \\f \\n"
                                                    + " \\r"
                                                    + " \\t \\uXXXX)");
                        };
                advance();
            } else {
                unit = this.c;
                advance();
            }

            if (high >= 0) {
                if (!Character.isLowSurrogate((char) unit) || escaped != highEscaped) {
                    throw highPosition.fail(unpaired(high));
                }

                append(out, start, (char) high, (char) unit);
                high = -1;
            } else if (Character.isHighSurrogate((char) unit)) {
                high = unit;
                highEscaped = escaped;
                highPosition = charPosition;
            } else {
                if (Character.isLowSurrogate((char) unit)) {
                    throw charPosition.fail(unpaired(unit));
                }

                append(out, start, (char) unit);
            }
        }

        throw fail(
                "unterminated string (it starts at line "
                        + start.line
                        + ", column "
                        + start.column
                        + "; RFC 8259 section 7)");
    }

    private static String unpaired(int surrogate) {
        return "unpaired surrogate "
                + Text.codePoint(surrogate)
                + " in a string (a string must be Unicode text; RFC 8259 section 7, section 8.2)";
    }

    private void append(StringBuilder out, Position start, char... chars) {
        if (out.length() + chars.length > limits.maxStringLength()) {
            throw start.fail(
                    "string longer than maxStringLength (" + limits.maxStringLength() + ")");
        }

        out.append(chars);
    }

    private int hex4() {
        int result = 0;

        for (int i = 0; i < 4; i++) {
            advance();
            int digit = Character.digit(c, 16);
            if (c > 127 || digit < 0) {
                throw fail(
                        "invalid \\u escape: expected four hex digits but found "
                                + Text.found(c)
                                + " (RFC 8259 section 7)");
            }

            result = result << 4 | digit;
        }

        return result;
    }

    private JsonNumber number() {
        Position position = position();
        StringBuilder out = new StringBuilder();
        if (c == '-') {
            take(out, position);
        }

        if (c == '0') {
            take(out, position);
            if (isDigit(c)) {
                throw fail("leading zeros are not allowed (RFC 8259 section 6)");
            }
        } else {
            if (!isDigit(c)) {
                throw fail("expected a digit but found " + Text.found(c) + " (RFC 8259 section 6)");
            }

            digits(out, position);
        }

        if (c == '.') {
            take(out, position);
            if (!isDigit(c)) {
                throw fail(
                        "expected a digit after the decimal point but found "
                                + Text.found(c)
                                + " (RFC 8259 section 6)");
            }

            digits(out, position);
        }

        if (c == 'e' || c == 'E') {
            take(out, position);
            if (c == '+' || c == '-') {
                take(out, position);
            }

            if (!isDigit(c)) {
                throw fail(
                        "expected a digit in the exponent but found "
                                + Text.found(c)
                                + " (RFC 8259 section 6)");
            }

            digits(out, position);
        }

        return out.length() == 1 ? DIGITS[out.charAt(0) - '0'] : new JsonNumber(out.toString());
    }

    private void digits(StringBuilder out, Position position) {
        while (isDigit(c)) {
            take(out, position);
        }
    }

    private void take(StringBuilder out, Position position) {
        if (out.length() == limits.maxNumberLength()) {
            throw position.fail(
                    "number longer than maxNumberLength (" + limits.maxNumberLength() + ")");
        }

        out.append((char) c);
        advance();
    }

    private static boolean isDigit(int c) {
        return c >= '0' && c <= '9';
    }

    private void skipWhitespace() {
        while (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
            advance();
        }
    }

    private void advance() {
        if (c == '\r') {
            line++;
            column = 1L;
        } else if (c == '\n') {
            if (previous != '\r') {
                line++;
            }

            column = 1L;
        } else if (!Character.isLowSurrogate((char) c)
                || previous < 0
                || !Character.isHighSurrogate((char) previous)) {
            column++;
        }

        previous = c;
        c = read();
    }

    private int read() {
        try {
            int next = input.read();
            offset = input.offset();
            return next;
        } catch (Input.Failure e) {
            throw new JsonParseException(
                    e.getMessage(), line, column, e.offset, input.countsBytes());
        }
    }

    private Position position() {
        return new Position(line, column, offset, input.countsBytes());
    }

    private JsonParseException fail(String description) {
        return position().fail(description);
    }

    static {
        for (int i = 0; i < DIGITS.length; i++) {
            DIGITS[i] = new JsonNumber(Integer.toString(i));
        }
    }

    private static final class ArrayFrame implements Frame {
        final ArrayList<JsonValue> values = new ArrayList<>();

        @Override
        public int size() {
            return values.size();
        }
    }

    private sealed interface Frame {
        int size();
    }

    private static final class ObjectFrame implements Frame {
        final LinkedHashMap<String, JsonValue> members = new LinkedHashMap<>();
        String name;

        @Override
        public int size() {
            return members.size();
        }
    }

    private record Position(long line, long column, long offset, boolean bytes) {
        JsonParseException fail(String description) {
            return new JsonParseException(description, line, column, offset, bytes);
        }
    }
}
