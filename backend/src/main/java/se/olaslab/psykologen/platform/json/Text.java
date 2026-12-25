package se.olaslab.psykologen.platform.json;

/** Utdrag ur JSON till felmeddelanden. */
final class Text {
    static final int MAX_EXCERPT = 40;

    private Text() {}

    static String codePoint(int c) {
        return String.format("U+%04X", c);
    }

    static String found(int c) {
        if (c < 0) {
            return "end of input";
        }

        if (c >= 32 && c < 127) {
            return c == 39 ? "\"'\"" : "'" + (char) c + "'";
        }

        return codePoint(c);
    }

    static String excerpt(String text) {
        StringBuilder out = new StringBuilder("\"");
        int length = Math.min(text.length(), MAX_EXCERPT);
        appendEscaped(out, text, length);
        out.append('"');
        if (length < text.length()) {
            out.append("... (").append(text.length()).append(" characters)");
        }

        return out.toString();
    }

    static void appendEscaped(StringBuilder out, String text, int length) {
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c >= ' ' && c < 127 && c != '"' && c != '\\') {
                out.append(c);
            } else if (c != '"' && c != '\\') {
                out.append(String.format("\\u%04x", Integer.valueOf(c)));
            } else {
                out.append('\\').append(c);
            }
        }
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
}
