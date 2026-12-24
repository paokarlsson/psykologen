package se.olaslab.psykologen.platform.json;

/** Skriver vägen till ett värde, som {@code $.namn[0]}. */
final class Paths {
    static final String ROOT = "$";

    private Paths() {}

    static String member(String path, String name) {
        if (isIdentifier(name)) {
            return path + "." + name;
        }

        StringBuilder out = new StringBuilder(path).append("[\"");
        Text.appendEscaped(out, name, name.length());
        return out.append("\"]").toString();
    }

    static String element(String path, int index) {
        return path + "[" + index + "]";
    }

    private static boolean isIdentifier(String name) {
        if (name.isEmpty()) {
            return false;
        }

        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean allowed = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == '$';
            if (!allowed && (i <= 0 || c < '0' || c > '9')) {
                return false;
            }
        }

        return true;
    }
}
