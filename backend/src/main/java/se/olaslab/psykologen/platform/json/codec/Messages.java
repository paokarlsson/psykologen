package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonArray;
import se.olaslab.psykologen.platform.json.JsonBoolean;
import se.olaslab.psykologen.platform.json.JsonNull;
import se.olaslab.psykologen.platform.json.JsonNumber;
import se.olaslab.psykologen.platform.json.JsonObject;
import se.olaslab.psykologen.platform.json.JsonString;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.Collection;

/** Texterna i felen. */
final class Messages {
    static final int MAX_EXCERPT = 40;
    static final int MAX_EXCEPTION_MESSAGE = 200;
    static final int MAX_CHOICES = 200;

    private Messages() {}

    static String excerpt(String text) {
        StringBuilder out = new StringBuilder(72).append('"');
        int length = Math.min(text.length(), MAX_EXCERPT);
        appendEscaped(out, text, length, true);
        out.append('"');
        if (length < text.length()) {
            out.append("... (").append(text.length()).append(" characters)");
        }

        return out.toString();
    }

    static String clean(String text, int maxLength) {
        StringBuilder out = new StringBuilder(Math.min(text.length(), maxLength) + 32);
        int length = Math.min(text.length(), maxLength);
        appendEscaped(out, text, length, false);
        if (length < text.length()) {
            out.append("... (").append(text.length()).append(" characters)");
        }

        return out.toString();
    }

    static String number(JsonNumber jsonNumber) {
        String text = jsonNumber.text();
        return text.length() <= MAX_EXCERPT
                ? text
                : text.substring(0, MAX_EXCERPT) + "... (" + text.length() + " characters)";
    }

    static void appendEscaped(StringBuilder out, String text, int length, boolean quoted) {
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c >= ' ' && c < 127) {
                if (quoted && (c == '"' || c == '\\')) {
                    out.append('\\');
                }

                out.append(c);
            } else {
                out.append("\\u");
                String hexString = Integer.toHexString(c);
                out.append("0".repeat(4 - hexString.length())).append(hexString);
            }
        }
    }

    static String choices(Collection<String> values) {
        StringBuilder out = new StringBuilder();
        int length = 0;

        for (String text : values) {
            String excerpt = excerpt(text);
            if (length > 0 && out.length() + excerpt.length() + 2 > MAX_CHOICES) {
                out.append(", ... (").append(values.size()).append(" in total)");
                return out.toString();
            }

            if (length > 0) {
                out.append(", ");
            }

            out.append(excerpt);
            length++;
        }

        return out.toString();
    }

    static String typeName(JsonValue value) {
        return switch (value) {
            case JsonObject object -> "object";
            case JsonArray array -> "array";
            case JsonString jsonString -> "string";
            case JsonNumber jsonNumber -> "number";
            case JsonBoolean jsonBoolean -> "boolean";
            case JsonNull jsonNull -> "null";
        };
    }

    static String expected(String text, JsonValue value) {
        return "expected " + text + " but found " + typeName(value);
    }

    static String rejected(RuntimeException e) {
        return "invalid value: " + describe(e);
    }

    static String describe(RuntimeException e) {
        String message = e.getMessage();
        return message != null && !message.isEmpty()
                ? clean(message, MAX_EXCEPTION_MESSAGE)
                : "(no message)";
    }
}
