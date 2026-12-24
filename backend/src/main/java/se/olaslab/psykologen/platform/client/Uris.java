package se.olaslab.psykologen.platform.client;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Kontrollerar basadressen och anropens vägar innan de används. */
final class Uris {
    static final String DOT_SEGMENT =
            "the path has a segment that is . or .. (also as %2e or %2E, or with ;parameters),"
                    + " which is not allowed: a server resolves it to another path";
    static final String BASE_DOT_SEGMENT =
            "baseUri has a path with a segment that is . or .. (also as %2e or %2E, or with"
                    + " ;parameters), which is not allowed: a server resolves it to another path";
    private static final int MAX_QUOTED_PATH = 200;
    private static final int MAX_QUOTED_SCHEME = 20;

    private Uris() {}

    static List<String> baseProblems(URI uri) {
        List<String> result = new ArrayList<>();
        if (!uri.isAbsolute()) {
            result.add("baseUri is relative: it needs the scheme http or https and a host");
            return result;
        }

        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            result.add(
                    "baseUri has the scheme "
                            + Text.limit(Text.ascii(uri.getScheme()), MAX_QUOTED_SCHEME)
                            + ": only http and https are supported");
        }

        if (uri.isOpaque()) {
            result.add("baseUri has no host (it is not of the form scheme://host)");
            return result;
        }

        if (uri.getRawUserInfo() != null) {
            result.add(
                    "baseUri has userinfo: credentials belong in a header such as Authorization");
        }

        if (uri.getHost() == null) {
            result.add("baseUri has no host (a host name has letters, digits, - and . only)");
        }

        int port = uri.getPort();
        if (uri.getHost() != null && (port == 0 || port > 65535)) {
            result.add("baseUri has the port " + port + ": it must be between 1 and 65535");
        }

        if (uri.getRawQuery() != null) {
            result.add("baseUri has a query: give it with the path of each request");
        }

        if (uri.getRawFragment() != null) {
            result.add("baseUri has a fragment");
        }

        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        int firstInvalid = firstInvalid(path, false);
        if (firstInvalid >= 0) {
            result.add(
                    "baseUri has a path with "
                            + Text.describe(path.charAt(firstInvalid))
                            + " at index "
                            + firstInvalid
                            + ", which is not allowed in a URI path (RFC 3986 3.3)");
        }

        if (hasDotSegment(path)) {
            result.add(BASE_DOT_SEGMENT);
        }

        return result;
    }

    static String base(URI uri) {
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        if (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }

        return uri.getScheme().toLowerCase(Locale.ROOT) + "://" + uri.getRawAuthority() + path;
    }

    static Optional<String> pathProblem(String path) {
        int queryMark = path.indexOf('?');
        int fragmentMark = path.indexOf('#');
        int pathEnd = path.length();
        if (queryMark >= 0) {
            pathEnd = queryMark;
        }

        if (fragmentMark >= 0 && fragmentMark < pathEnd) {
            pathEnd = fragmentMark;
        }

        String quoted =
                "\"" + Text.limit(Text.ascii(path.substring(0, pathEnd)), MAX_QUOTED_PATH) + "\"";
        if (!path.startsWith("/")) {
            return Optional.of("the path " + quoted + " must start with /");
        }

        if (fragmentMark >= 0) {
            return Optional.of("the path " + quoted + " has a fragment (#), which is never sent");
        }

        int invalidInPath = firstInvalid(path.substring(0, pathEnd), false);
        if (invalidInPath >= 0) {
            return Optional.of(
                    "the path "
                            + quoted
                            + " has "
                            + Text.describe(path.charAt(invalidInPath))
                            + " at index "
                            + invalidInPath
                            + ", which is not allowed in a URI path (RFC 3986 3.3); percent-encode"
                            + " it");
        }

        if (hasDotSegment(path.substring(0, pathEnd))) {
            return Optional.of(DOT_SEGMENT);
        }

        if (queryMark >= 0) {
            int invalidInQuery = firstInvalid(path.substring(queryMark + 1), true);
            if (invalidInQuery >= 0) {
                return Optional.of(
                        "the query of the path "
                                + quoted
                                + " has a character that is not allowed in a URI query (RFC 3986"
                                + " 3.4) at index "
                                + (queryMark + 1 + invalidInQuery)
                                + "; percent-encode it");
            }
        }

        return Optional.empty();
    }

    static int firstInvalid(String text, boolean query) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '%') {
                if (i + 2 >= text.length()
                        || !isHex(text.charAt(i + 1))
                        || !isHex(text.charAt(i + 2))) {
                    return i;
                }

                i += 2;
            } else if (!isPchar(c) && c != '/' && (!query || c != '?')) {
                return i;
            }
        }

        return -1;
    }

    static boolean hasDotSegment(String path) {
        int start = 0;
        int semicolon = path.indexOf(';');

        while (true) {
            int slash = path.indexOf('/', start);
            int end = slash < 0 ? path.length() : slash;
            if (semicolon >= 0 && semicolon < start) {
                semicolon = path.indexOf(';', start);
            }

            if (isDotSegment(path, start, semicolon >= 0 && semicolon < end ? semicolon : end)) {
                return true;
            }

            if (slash < 0) {
                return false;
            }

            start = slash + 1;
        }
    }

    private static boolean isDotSegment(String path, int start, int end) {
        int dots = 0;

        int pos;
        for (pos = start; pos < end && dots < 3; dots++) {
            if (path.charAt(pos) == '.') {
                pos++;
            } else {
                if (end - pos < 3 || !path.regionMatches(true, pos, "%2e", 0, 3)) {
                    return false;
                }

                pos += 3;
            }
        }

        return pos == end && (dots == 1 || dots == 2);
    }

    private static boolean isPchar(char c) {
        return (c < 'a' || c > 'z') && (c < 'A' || c > 'Z') && (c < '0' || c > '9')
                ? "-._~!$&'()*+,;=:@".indexOf(c) >= 0
                : true;
    }

    private static boolean isHex(char c) {
        return c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F';
    }

    static String withoutQuery(URI uri) {
        String text =
                uri.getScheme()
                        + "://"
                        + uri.getRawAuthority()
                        + (uri.getRawPath() == null ? "" : uri.getRawPath());
        return Text.ascii(text);
    }
}
