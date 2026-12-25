package se.olaslab.psykologen.platform.json;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;
import java.util.Objects;

/** Skriver JSON som text, kompakt eller indragen. */
final class TextWriter {
    private static final char[] HEX = "0123456789abcdef".toCharArray();
    private final Appendable out;
    private final boolean pretty;

    private TextWriter(Appendable out, boolean pretty) {
        this.out = out;
        this.pretty = pretty;
    }

    static void write(JsonValue value, Appendable out, boolean pretty) throws IOException {
        new TextWriter(out, pretty).value(value);
    }

    private void value(JsonValue value) throws IOException {
        List<Frame> frames = new ArrayList<>();
        var current = value;

        while (true) {
            if (current != null) {
                Objects.requireNonNull(current);
                switch (current) {
                    case JsonObject object
                    when object.isEmpty():
                        out.append("{}");
                        break;
                    case JsonArray array
                    when array.isEmpty():
                        out.append("[]");
                        break;
                    case JsonObject object2:
                        out.append('{');
                        frames.add(new ObjectFrame(object2.members().entrySet().iterator()));
                        break;
                    case JsonArray array2:
                        out.append('[');
                        frames.add(new ArrayFrame(array2.values().iterator()));
                        break;
                    case JsonString jsonString:
                        string(jsonString.value());
                        break;
                    case JsonNumber jsonNumber:
                        out.append(jsonNumber.text());
                        break;
                    case JsonBoolean jsonBoolean:
                        out.append(jsonBoolean.value() ? "true" : "false");
                        break;
                    case JsonNull jsonNull:
                        out.append("null");
                        break;
                }
            }

            if (frames.isEmpty()) {
                return;
            }

            Frame frame = frames.getLast();
            boolean nonEmpty =
                    current instanceof JsonObject object3 && !object3.isEmpty()
                            || current instanceof JsonArray array3 && !array3.isEmpty();

            JsonValue next =
                    switch (frame) {
                        case ArrayFrame arrayFrame ->
                                arrayFrame.remaining().hasNext()
                                        ? arrayFrame.remaining().next()
                                        : null;
                        case ObjectFrame objectFrame -> {
                            if (!objectFrame.remaining().hasNext()) {
                                yield null;
                            } else {
                                var entry = objectFrame.remaining().next();
                                separator(nonEmpty, frames.size());
                                string(entry.getKey());
                                out.append(pretty ? ": " : ":");
                                yield entry.getValue();
                            }
                        }
                    };

            current = next;
            if (current == null) {
                frames.removeLast();
                if (pretty) {
                    newline(frames.size());
                }

                out.append((frame instanceof ArrayFrame ? ']' : '}'));
            } else if (frame instanceof ArrayFrame) {
                separator(nonEmpty, frames.size());
            }
        }
    }

    private void separator(boolean first, int depth) throws IOException {
        if (!first) {
            out.append(',');
        }

        if (pretty) {
            newline(depth);
        }
    }

    private void newline(int depth) throws IOException {
        out.append('\n');

        for (int i = 0; i < depth; i++) {
            out.append("  ");
        }
    }

    private void string(String text) throws IOException {
        out.append('"');
        int length = text.length();
        int start = 0;

        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);

            String escape =
                    switch (c) {
                        case '\b' -> "\\b";
                        case '\t' -> "\\t";
                        case '\n' -> "\\n";
                        case '\f' -> "\\f";
                        case '\r' -> "\\r";
                        case '"' -> "\\\"";
                        case '\\' -> "\\\\";
                        default ->
                                c >= ' ' && c != 127 && c != 8232 && c != 8233
                                        ? null
                                        : unicodeEscape(c);
                    };
            if (escape != null) {
                out.append(text, start, i).append(escape);
                start = i + 1;
            }
        }

        out.append(text, start, length).append('"');
    }

    private static String unicodeEscape(char c) {
        return new String(
                new char[] {
                    '\\', 'u', HEX[c >> '\f'], HEX[c >> '\b' & 15], HEX[c >> 4 & 15], HEX[c & 15]
                });
    }

    private record ArrayFrame(Iterator<JsonValue> remaining) implements Frame {}

    private sealed interface Frame {}

    private record ObjectFrame(Iterator<Entry<String, JsonValue>> remaining) implements Frame {}
}
