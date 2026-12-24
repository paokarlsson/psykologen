package se.olaslab.psykologen.platform.client;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Vilka huvuden ett anrop får ha, och hur namn och värden ska se ut. */
final class HeaderRules {
    static final List<String> FORBIDDEN =
            List.of(
                    "Connection",
                    "Content-Length",
                    "Content-Type",
                    "Expect",
                    "Host",
                    "Keep-Alive",
                    "Proxy-Connection",
                    "TE",
                    "Trailer",
                    "Transfer-Encoding",
                    "Upgrade");
    private static final int MAX_QUOTED_NAME = 40;

    private HeaderRules() {}

    static Optional<String> problem(String name, String value) {
        var nameProblem = nameProblem(name);
        if (nameProblem.isPresent()) {
            return nameProblem;
        }

        for (String quoted : FORBIDDEN) {
            if (quoted.equalsIgnoreCase(name)) {
                return Optional.of(
                        "header "
                                + name
                                + " is not allowed: "
                                + (quoted.equals("Content-Type")
                                        ? "json(...) sets it"
                                        : "the client sets it"));
            }
        }

        return valueProblem(value).map(problem -> "the value of header " + name + " " + problem);
    }

    private static Optional<String> nameProblem(String name) {
        if (name.isEmpty()) {
            return Optional.of("a header name is empty");
        }

        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!isTchar(c)) {
                String shown =
                        name.substring(0, Math.min(i, MAX_QUOTED_NAME))
                                + (i > MAX_QUOTED_NAME ? "..." : "");
                return Optional.of(
                        "a header name is not a token (RFC 9110 5.6.2): "
                                + (i == 0 ? "it starts with " : "\"" + shown + "\" is followed by ")
                                + Text.describe(c));
            }
        }

        return Optional.empty();
    }

    private static Optional<String> valueProblem(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean allowed = c >= '!' && c <= '~' || c == ' ' || c == '\t';
            if (!allowed) {
                return Optional.of(
                        "has "
                                + Text.describe(c)
                                + " at index "
                                + i
                                + " (allowed: visible ASCII, space and tab)");
            }
        }

        if (!value.isEmpty() && isBlank(value.charAt(0))) {
            return Optional.of("starts with a space or tab");
        }

        return !value.isEmpty() && isBlank(value.charAt(value.length() - 1))
                ? Optional.of("ends with a space or tab")
                : Optional.empty();
    }

    private static boolean isBlank(char c) {
        return c == ' ' || c == '\t';
    }

    static boolean isTchar(char c) {
        return (c < 'a' || c > 'z') && (c < 'A' || c > 'Z') && (c < '0' || c > '9')
                ? "!#$%&'*+-.^_`|~".indexOf(c) >= 0
                : true;
    }

    static boolean sameName(String name, String other) {
        return name.toLowerCase(Locale.ROOT).equals(other.toLowerCase(Locale.ROOT));
    }

    record Header(String name, String value) {}
}
