package se.olaslab.psykologen.platform.client;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Utdrag ur svar för felmeddelanden, med hemligheter dolda och styrtecken skrivna som {@code
 * \\uXXXX}.
 */
final class Text {
    static final int MAX_EXCERPT = 1000;
    static final int EXCERPT_BYTES = 8192;
    static final String HIDDEN = "<hidden>";
    private static final String CUT = "...";
    private static final int ESCAPE_LENGTH = 6;

    private Text() {}

    static String excerpt(byte[] bytes, int length, boolean cutAlready, List<String> secrets) {
        boolean cut = cutAlready || length > EXCERPT_BYTES;
        int byteCount = Math.min(length, EXCERPT_BYTES);
        if (cut) {
            byteCount = wholeCharacters(bytes, byteCount);
        }

        String text = hide(new String(bytes, 0, byteCount, StandardCharsets.UTF_8), secrets, cut);
        if (text.length() <= MAX_EXCERPT) {
            return escape(text) + (cut ? CUT : "");
        }

        int end = MAX_EXCERPT;
        if (Character.isHighSurrogate(text.charAt(end - 1))
                && Character.isLowSurrogate(text.charAt(end))) {
            end--;
        }

        return escape(text.substring(0, end)) + CUT;
    }

    static int wholeCharacters(byte[] bytes, int length) {
        int lead = length - 1;

        while (lead >= 0 && length - lead <= 3 && (bytes[lead] & 192) == 128) {
            lead--;
        }

        if (lead < 0) {
            return length;
        }

        int leadByte = bytes[lead] & 255;
        int needed = leadByte >= 240 ? 4 : (leadByte >= 224 ? 3 : (leadByte >= 192 ? 2 : 1));
        return leadByte < 248 && length - lead < needed ? lead : length;
    }

    static String hide(String text, List<String> secrets, boolean cut) {
        if (secrets.isEmpty() || text.isEmpty()) {
            return text;
        }

        boolean[] hidden = new boolean[text.length()];
        boolean found = false;

        for (String secret : secrets) {
            if (!secret.isEmpty()) {
                for (int i = text.indexOf(secret); i >= 0; i = text.indexOf(secret, i + 1)) {
                    Arrays.fill(hidden, i, i + secret.length(), true);
                    found = true;
                }

                if (cut) {
                    for (int j = Math.max(0, text.length() - secret.length() + 1);
                            j < text.length();
                            j++) {
                        if (text.regionMatches(j, secret, 0, text.length() - j)) {
                            Arrays.fill(hidden, j, text.length(), true);
                            found = true;
                            break;
                        }
                    }
                }
            }
        }

        if (!found) {
            return text;
        }

        StringBuilder out = new StringBuilder(text.length());

        for (int k = 0; k < text.length(); k++) {
            if (!hidden[k]) {
                out.append(text.charAt(k));
            } else if (k == 0 || !hidden[k - 1]) {
                out.append(HIDDEN);
            }
        }

        return out.toString();
    }

    static String escape(String text) {
        return escapeWhere(
                text,
                i ->
                        mustEscape(text.charAt(i))
                                || Character.isSurrogate(text.charAt(i)) && !paired(text, i));
    }

    private static boolean paired(String text, int index) {
        char c = text.charAt(index);
        return Character.isHighSurrogate(c)
                ? index + 1 < text.length() && Character.isLowSurrogate(text.charAt(index + 1))
                : index > 0 && Character.isHighSurrogate(text.charAt(index - 1));
    }

    static boolean mustEscape(char c) {
        return c <= 31
                || c >= 127 && c <= 159
                || c == 8232
                || c == 8233
                || c == 1564
                || c == 8206
                || c == 8207
                || c >= 8234 && c <= 8238
                || c >= 8294 && c <= 8297;
    }

    static String ascii(String text) {
        return escapeWhere(text, i -> text.charAt(i) < ' ' || text.charAt(i) > '~');
    }

    private static String escapeWhere(String text, IntPredicate mustEscape) {
        StringBuilder out = null;

        for (int i = 0; i < text.length(); i++) {
            if (mustEscape.test(i)) {
                if (out == null) {
                    out = new StringBuilder(text.length() + 16).append(text, 0, i);
                }

                out.append(String.format("\\u%04x", Integer.valueOf(text.charAt(i))));
            } else if (out != null) {
                out.append(text.charAt(i));
            }
        }

        return out == null ? text : out.toString();
    }

    static String limit(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        int end = maxLength - CUT.length();
        int backslash = text.lastIndexOf('\\', end - 1);
        if (backslash >= 0
                && backslash > end - ESCAPE_LENGTH
                && backslash + 1 < text.length()
                && text.charAt(backslash + 1) == 'u') {
            end = backslash;
        }

        return text.substring(0, end) + CUT;
    }

    static String describe(char c) {
        if (c >= '!' && c <= '~') {
            return c == '\'' ? "\"'\"" : "'" + c + "'";
        }

        String name =
                switch (c) {
                    case '\u0000' -> " (NUL)";
                    case '\t' -> " (tab)";
                    case '\n' -> " (LF)";
                    case '\r' -> " (CR)";
                    case ' ' -> " (space)";
                    default -> "";
                };
        return c < 128
                ? String.format("U+%04X", Integer.valueOf(c)) + name
                : "a character outside ASCII";
    }
}
