package se.olaslab.psykologen.platform.json;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Läser och skriver JSON. */
public final class Json {
    private Json() {}

    public static JsonValue parse(String text) {
        return parse(text, JsonLimits.DEFAULT);
    }

    public static JsonValue parse(String text, JsonLimits limits) {
        Objects.requireNonNull(text, "text");
        return Parser.parse(Input.of(text, limits.maxInputSize()), limits);
    }

    public static JsonValue parse(byte[] utf8) {
        return parse(utf8, JsonLimits.DEFAULT);
    }

    public static JsonValue parse(byte[] utf8, JsonLimits limits) {
        Objects.requireNonNull(utf8, "utf8");
        return Parser.parse(Input.of(utf8, limits.maxInputSize()), limits);
    }

    public static JsonValue parse(InputStream utf8, JsonLimits limits) throws IOException {
        Objects.requireNonNull(utf8, "utf8");

        try {
            return Parser.parse(Input.of(utf8, limits.maxInputSize()), limits);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    public static String write(JsonValue value) {
        return toText(value, false);
    }

    public static String writePretty(JsonValue value) {
        return toText(value, true);
    }

    public static void writeUtf8(JsonValue value, OutputStream out) throws IOException {
        toStream(value, out, false);
    }

    private static String toText(JsonValue value, boolean pretty) {
        StringBuilder out = new StringBuilder();

        try {
            TextWriter.write(Objects.requireNonNull(value, "value"), out, pretty);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        return out.toString();
    }

    private static void toStream(JsonValue value, OutputStream out, boolean pretty)
            throws IOException {
        Objects.requireNonNull(value, "value");
        BufferedWriter bufferedWriter =
                new BufferedWriter(
                        new OutputStreamWriter(
                                Objects.requireNonNull(out, "out"), StandardCharsets.UTF_8));
        TextWriter.write(value, bufferedWriter, pretty);
        bufferedWriter.flush();
    }
}
