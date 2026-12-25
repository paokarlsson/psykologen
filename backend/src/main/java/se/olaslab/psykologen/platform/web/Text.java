package se.olaslab.psykologen.platform.web;

/** Säker text för loggen och felsvaren. */
final class Text {
    static final int MAX_QUOTED = 40;
    static final int MAX_LOGGED = 200;

    private Text() {}

    static String escape(String text, int maxLength) {
        if (text == null) {
            return "null";
        }

        int length = Math.min(text.length(), maxLength);
        StringBuilder out = new StringBuilder(length + 8);

        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                out.append("\\\\");
            } else if (c == '"') {
                out.append("\\\"");
            } else if (c >= ' ' && c <= '~') {
                out.append(c);
            } else if (c <= 255) {
                out.append("\\x")
                        .append(Character.forDigit(c >> 4, 16))
                        .append(Character.forDigit(c & 15, 16));
            } else {
                out.append("\\u");

                for (int j = 12; j >= 0; j -= 4) {
                    out.append(Character.forDigit(c >> j & 15, 16));
                }
            }
        }

        if (text.length() > length) {
            out.append("...");
        }

        return out.toString();
    }

    /** Ett token enligt RFC 9110, avsnitt 5.6.2. */
    static boolean isToken(String text) {
        if (text.isEmpty()) {
            return false;
        }

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean allowed =
                    c >= 'a' && c <= 'z'
                            || c >= 'A' && c <= 'Z'
                            || c >= '0' && c <= '9'
                            || "!#$%&'*+-.^_`|~".indexOf(c) >= 0;
            if (!allowed) {
                return false;
            }
        }

        return true;
    }

    static String quote(String text) {
        return "\"" + escape(text, MAX_QUOTED) + "\"";
    }

    static String truncate(String text, int maxLength) {
        String result = text;
        if (text.length() > maxLength) {
            int length = maxLength - 3;
            if (Character.isHighSurrogate(text.charAt(length - 1))) {
                length--;
            }

            result = text.substring(0, length) + "...";
        }

        return wellFormed(result);
    }

    static String wellFormed(String text) {
        StringBuilder out = null;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean pair =
                    Character.isHighSurrogate(c)
                            && i + 1 < text.length()
                            && Character.isLowSurrogate(text.charAt(i + 1));
            if (pair) {
                if (out != null) {
                    out.append(c).append(text.charAt(i + 1));
                }

                i++;
            } else if (Character.isSurrogate(c)) {
                if (out == null) {
                    out = new StringBuilder(text.length()).append(text, 0, i);
                }

                out.append('�');
            } else if (out != null) {
                out.append(c);
            }
        }

        return out == null ? text : out.toString();
    }
}
