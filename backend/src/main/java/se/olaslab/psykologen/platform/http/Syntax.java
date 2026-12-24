package se.olaslab.psykologen.platform.http;

/** Teckenklasserna i RFC 9110 och RFC 3986, och säker text för loggen. */
final class Syntax {
    static final int MAX_LOGGED = 200;

    private Syntax() {}

    static boolean isTchar(char c) {
        return c < 128 && (isAlpha(c) || isDigit(c) || "!#$%&'*+-.^_`|~".indexOf(c) >= 0);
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

    static boolean isAlpha(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    static boolean isHexDigit(char c) {
        return isDigit(c) || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F';
    }

    static boolean isWhitespace(char c) {
        return c == ' ' || c == '\t';
    }

    static boolean isFieldValueChar(char c) {
        return c == '\t' || c >= ' ' && c <= '~' || c >= 128 && c <= 255;
    }

    static boolean isUnreserved(char c) {
        return isAlpha(c) || isDigit(c) || c == '-' || c == '.' || c == '_' || c == '~';
    }

    static boolean isSubDelim(char c) {
        return "!$&'()*+,;=".indexOf(c) >= 0;
    }

    static boolean isUriPart(String text, int start, int end, String alsoAllowed) {
        for (int i = start; i < end; i++) {
            char c = text.charAt(i);
            if (c == '%') {
                if (i + 2 >= end
                        || !isHexDigit(text.charAt(i + 1))
                        || !isHexDigit(text.charAt(i + 2))) {
                    return false;
                }

                i += 2;
            } else if (!isUnreserved(c)
                    && !isSubDelim(c)
                    && c != ':'
                    && c != '@'
                    && alsoAllowed.indexOf(c) < 0) {
                return false;
            }
        }

        return true;
    }

    static boolean isHostAndPort(String text) {
        int pos;
        if (text.startsWith("[")) {
            int bracket = text.indexOf(']');
            if (bracket < 2) {
                return false;
            }

            for (int i = 1; i < bracket; i++) {
                char c = text.charAt(i);
                if (!isUnreserved(c) && !isSubDelim(c) && c != ':') {
                    return false;
                }
            }

            pos = bracket + 1;
        } else {
            pos = 0;

            while (pos < text.length() && text.charAt(pos) != ':') {
                char c = text.charAt(pos);
                if (c == '%') {
                    if (pos + 2 >= text.length()
                            || !isHexDigit(text.charAt(pos + 1))
                            || !isHexDigit(text.charAt(pos + 2))) {
                        return false;
                    }

                    pos += 3;
                } else {
                    if (!isUnreserved(c) && !isSubDelim(c)) {
                        return false;
                    }

                    pos++;
                }
            }
        }

        if (pos == text.length()) {
            return true;
        }

        if (text.charAt(pos) != ':') {
            return false;
        }

        for (int i = pos + 1; i < text.length(); i++) {
            if (!isDigit(text.charAt(i))) {
                return false;
            }
        }

        return true;
    }

    static String escape(String text) {
        if (text == null) {
            return "null";
        }

        StringBuilder out = new StringBuilder(Math.min(text.length(), MAX_LOGGED) + 8);
        int length = Math.min(text.length(), MAX_LOGGED);

        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                out.append("\\\\");
            } else if (c >= ' ' && c <= '~') {
                out.append(c);
            } else if (c <= 255) {
                out.append("\\x")
                        .append(Character.forDigit(c >> 4, 16))
                        .append(Character.forDigit(c & 15, 16));
            } else {
                out.append(String.format("\\u%04x", Integer.valueOf(c)));
            }
        }

        if (text.length() > length) {
            out.append("...");
        }

        return out.toString();
    }
}
