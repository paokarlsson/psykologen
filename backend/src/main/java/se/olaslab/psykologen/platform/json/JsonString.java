package se.olaslab.psykologen.platform.json;

import java.util.Objects;

/** En JSON-sträng. */
public record JsonString(String value) implements JsonValue {
    public JsonString {
        checkText(value, "string");
    }

    public static JsonString of(String value) {
        return new JsonString(value);
    }

    @Override
    public String toString() {
        return Json.write(this);
    }

    static String checkText(String text, String what) {
        Objects.requireNonNull(text, what);
        int length = text.length();

        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c)
                    && i + 1 < length
                    && Character.isLowSurrogate(text.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(c)) {
                throw new IllegalArgumentException(
                        what
                                + " contains an unpaired surrogate "
                                + Text.codePoint(c)
                                + " at index "
                                + i);
            }
        }

        return text;
    }
}
