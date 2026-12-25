package se.olaslab.psykologen.platform.security;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Regler för användarnamn, och säker text för loggen. */
final class Names {
    static final int MAX_USERNAME_CHARS = 256;
    static final int MAX_ROLE_CHARS = 100;

    private Names() {}

    static String username(String name, String normalized) {
        Objects.requireNonNull(name, normalized);
        if (!name.isEmpty() && name.length() <= MAX_USERNAME_CHARS) {
            return name;
        }

        throw new IllegalArgumentException(normalized + " must be 1 to 256 characters");
    }

    static Set<String> roles(Set<String> roles) {
        Objects.requireNonNull(roles, "roles");
        TreeSet<String> treeSet = new TreeSet<>();

        for (String role : roles) {
            Objects.requireNonNull(role, "role");
            if (role.isEmpty() || role.length() > MAX_ROLE_CHARS) {
                throw new IllegalArgumentException("a role must be 1 to 100 characters");
            }

            for (int i = 0; i < role.length(); i++) {
                char c = role.charAt(i);
                if (c < '!' || c > '~') {
                    throw new IllegalArgumentException(
                            "a role must be printable ASCII without spaces");
                }
            }

            treeSet.add(role);
        }

        return Collections.unmodifiableSortedSet(treeSet);
    }

    static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean pair =
                    Character.isHighSurrogate(c)
                            && i + 1 < text.length()
                            && Character.isLowSurrogate(text.charAt(i + 1));
            if (pair) {
                out.append(c).append(text.charAt(++i));
            } else if (c == '\\') {
                out.append("\\\\");
            } else if (!Character.isISOControl(c)
                    && !Character.isSurrogate(c)
                    && !breaksOrReorders(c)) {
                out.append(c);
            } else {
                out.append(String.format("\\u%04x", Integer.valueOf(c)));
            }
        }

        return out.toString();
    }

    private static boolean breaksOrReorders(char c) {
        return c == 8232
                || c == 8233
                || c == 1564
                || c == 8206
                || c == 8207
                || c >= 8234 && c <= 8238
                || c >= 8294 && c <= 8297
                || c == '\ufeff';
    }
}
