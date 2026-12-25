package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Headers;
import se.olaslab.psykologen.platform.http.Headers.Field;
import se.olaslab.psykologen.platform.http.Response;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Ser till att personliga svar inte sparas i en delad cache. */
public final class CacheControl {
    private CacheControl() {}

    public static Response withoutSharedCache(Response response) {
        var directives = directives(response.headers());
        boolean alreadyPrivate =
                directives != null
                        && !shared(directives)
                        && directives.stream()
                                .anyMatch(
                                        directive ->
                                                !directive.argument()
                                                        && (directive.name().equals("no-store")
                                                                || directive
                                                                        .name()
                                                                        .equals("private")));
        return alreadyPrivate ? response : noStore(response);
    }

    public static Response forIdentity(Response response) {
        var directives = directives(response.headers());
        boolean chosenByHandler =
                directives != null && !directives.isEmpty() && !shared(directives);
        return chosenByHandler ? response : noStore(response);
    }

    private static boolean shared(List<Directive> directives) {
        return directives.stream()
                .anyMatch(
                        directive ->
                                directive.name().equals("public")
                                        || directive.name().equals("s-maxage"));
    }

    /** Direktiven i svarets Cache-Control, eller null när ett huvud inte går att tolka. */
    private static List<Directive> directives(Headers headers) {
        List<Directive> directives = new ArrayList<>();

        for (String header : headers.all("Cache-Control")) {
            int length = header.length();
            int pos = 0;

            while (pos < length) {
                if (isWhitespace(header.charAt(pos)) || header.charAt(pos) == ',') {
                    pos++;
                    continue;
                }

                int nameStart = pos;

                while (pos < length && isTokenChar(header.charAt(pos))) {
                    pos++;
                }

                if (pos == nameStart) {
                    return null;
                }

                String name = header.substring(nameStart, pos).toLowerCase(Locale.ROOT);
                boolean argument = pos < length && header.charAt(pos) == '=';
                if (argument) {
                    pos = argumentEnd(header, pos + 1);
                    if (pos < 0) {
                        return null;
                    }
                }

                directives.add(new Directive(name, argument));

                while (pos < length && isWhitespace(header.charAt(pos))) {
                    pos++;
                }

                if (pos < length && header.charAt(pos) != ',') {
                    return null;
                }
            }
        }

        return directives;
    }

    private static int argumentEnd(String header, int pos) {
        int length = header.length();
        if (pos < length && header.charAt(pos) == '"') {
            pos++;

            while (pos < length) {
                char c = header.charAt(pos++);
                if (c == '"') {
                    return pos;
                }

                if (c == '\\') {
                    if (pos == length) {
                        return -1;
                    }

                    pos++;
                }
            }

            return -1;
        }

        int start = pos;

        while (pos < length && isTokenChar(header.charAt(pos))) {
            pos++;
        }

        return pos == start ? -1 : pos;
    }

    private static Response noStore(Response response) {
        List<Headers.Field> fields = new ArrayList<>();

        for (Field field : response.headers().fields()) {
            if (!field.name().equalsIgnoreCase("Cache-Control")) {
                fields.add(field);
            }
        }

        fields.add(new Field("Cache-Control", "no-store"));
        return new Response(response.status(), Headers.of(fields), response.body());
    }

    private static boolean isWhitespace(char c) {
        return c == ' ' || c == '\t';
    }

    private static boolean isTokenChar(char c) {
        return c >= 'a' && c <= 'z'
                || c >= 'A' && c <= 'Z'
                || c >= '0' && c <= '9'
                || "!#$%&'*+-.^_`|~".indexOf(c) >= 0;
    }

    private record Directive(String name, boolean argument) {}
}
