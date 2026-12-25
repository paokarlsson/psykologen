package se.olaslab.psykologen.platform.http;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Läser anropsraden och huvudena, och avgör hur kroppen är inramad. */
final class RequestParser {
    static final int MAX_EMPTY_LINES = 8;

    private RequestParser() {}

    static Head parse(ConnectionInput in, HttpLimits limits) throws IOException, ProtocolException {
        int emptyLines = 0;

        String line;
        while ((line = in.readLine(limits.maxRequestLineLength(), 414, "request-line")).isEmpty()) {
            if (++emptyLines > MAX_EMPTY_LINES) {
                throw new ProtocolException(
                        400, "too many empty lines before the request-line (RFC 9112 2.2)");
            }
        }

        int firstSpace = line.indexOf(' ');
        int secondSpace = firstSpace < 0 ? -1 : line.indexOf(' ', firstSpace + 1);
        if (firstSpace <= 0 || secondSpace < 0) {
            throw new ProtocolException(
                    400, "request-line is not method SP request-target SP version (RFC 9112 3)");
        }

        String method = line.substring(0, firstSpace);
        String target = line.substring(firstSpace + 1, secondSpace);
        HttpVersion version = version(line.substring(secondSpace + 1));
        if (!Syntax.isToken(method)) {
            throw new ProtocolException(400, "method is not a token (RFC 9110 9.1)");
        }

        if (target.isEmpty()) {
            throw new ProtocolException(400, "empty request-target (RFC 9112 3.2)");
        }

        for (int i = 0; i < target.length(); i++) {
            char c = target.charAt(i);
            if (c <= ' ' || c >= 127) {
                throw new ProtocolException(
                        400,
                        "control character, space or non-ASCII byte in the request-target (RFC 9112"
                                + " 3.2)");
            }
        }

        Target parsedTarget = target(method, target);
        Headers headers = headerSection(in, limits, "header section");
        return head(method, target, parsedTarget, version, headers, limits);
    }

    private static HttpVersion version(String text) throws ProtocolException {
        if (text.length() != 8
                || !text.startsWith("HTTP/")
                || !Syntax.isDigit(text.charAt(5))
                || text.charAt(6) != '.'
                || !Syntax.isDigit(text.charAt(7))) {
            throw new ProtocolException(400, "malformed HTTP-version (RFC 9112 2.3)");
        }

        return switch (text) {
            case "HTTP/1.1" -> HttpVersion.HTTP_1_1;
            case "HTTP/1.0" -> HttpVersion.HTTP_1_0;
            default ->
                    throw new ProtocolException(
                            505, "HTTP version not supported (RFC 9110 15.6.6)");
        };
    }

    private static Target target(String method, String target) throws ProtocolException {
        if (method.equals("CONNECT")) {
            throw new ProtocolException(
                    501, "CONNECT (authority-form) is not supported (RFC 9112 3.2.3)");
        }

        if (target.charAt(0) == '/') {
            return pathAndQuery(target, 0, null);
        }

        if (target.equals("*")) {
            if (!method.equals("OPTIONS")) {
                throw new ProtocolException(
                        400, "asterisk-form is only for OPTIONS (RFC 9112 3.2.4)");
            }

            return new Target("*", null, null);
        }

        String lowerCase = target.toLowerCase(Locale.ROOT);
        int authorityStart =
                lowerCase.startsWith("http://") ? 7 : (lowerCase.startsWith("https://") ? 8 : -1);
        if (authorityStart < 0) {
            throw new ProtocolException(
                    400,
                    "request-target is not in origin-form, absolute-form or asterisk-form (RFC 9112"
                            + " 3.2)");
        }

        int authorityEnd = authorityStart;

        while (authorityEnd < target.length()
                && target.charAt(authorityEnd) != '/'
                && target.charAt(authorityEnd) != '?') {
            authorityEnd++;
        }

        String authority = target.substring(authorityStart, authorityEnd);
        if (authority.indexOf('@') >= 0) {
            throw new ProtocolException(400, "userinfo in the request-target (RFC 9110 4.2.4)");
        }

        if (Syntax.isHostAndPort(authority) && !authority.isEmpty() && authority.charAt(0) != ':') {
            return pathAndQuery(target, authorityEnd, authority);
        }

        throw new ProtocolException(
                400, "invalid authority in the request-target (RFC 9110 4.2.1)");
    }

    private static Target pathAndQuery(String target, int start, String authority)
            throws ProtocolException {
        int queryMark = target.indexOf('?', start);
        int pathEnd = queryMark < 0 ? target.length() : queryMark;
        if (!Syntax.isUriPart(target, start, pathEnd, "/")) {
            throw new ProtocolException(400, "invalid character in the path (RFC 3986 3.3)");
        }

        String query = null;
        if (queryMark >= 0) {
            if (!Syntax.isUriPart(target, queryMark + 1, target.length(), "/?")) {
                throw new ProtocolException(400, "invalid character in the query (RFC 3986 3.4)");
            }

            query = target.substring(queryMark + 1);
        }

        String path = pathEnd == start ? "/" : target.substring(start, pathEnd);
        return new Target(path, query, authority);
    }

    static Headers headerSection(ConnectionInput in, HttpLimits limits, String what)
            throws IOException, ProtocolException {
        List<Headers.Field> fields = new ArrayList<>();
        int remaining = limits.maxHeaderSectionSize();

        while (true) {
            String line = in.readLine(Math.max(0, remaining - 2), 431, what);
            if (line.isEmpty()) {
                return Headers.of(fields);
            }

            if (fields.size() >= limits.maxHeaderCount()) {
                throw new ProtocolException(
                        431, "more than " + limits.maxHeaderCount() + " fields in the " + what);
            }

            remaining -= line.length() + 2;
            fields.add(field(line));
        }
    }

    private static Headers.Field field(String line) throws ProtocolException {
        if (Syntax.isWhitespace(line.charAt(0))) {
            throw new ProtocolException(
                    400, "obs-fold or whitespace at the start of a field line (RFC 9112 5.2, 2.2)");
        }

        int colon = line.indexOf(':');
        if (colon < 0) {
            throw new ProtocolException(400, "field line without a colon (RFC 9112 5)");
        }

        if (colon == 0) {
            throw new ProtocolException(400, "empty field name (RFC 9110 5.1)");
        }

        String name = line.substring(0, colon);
        if (Syntax.isWhitespace(name.charAt(name.length() - 1))) {
            throw new ProtocolException(
                    400, "whitespace between field name and colon (RFC 9112 5.1)");
        }

        if (!Syntax.isToken(name)) {
            throw new ProtocolException(400, "field name is not a token (RFC 9110 5.1)");
        }

        int start = colon + 1;
        int end = line.length();

        while (start < end && Syntax.isWhitespace(line.charAt(start))) {
            start++;
        }

        while (end > start && Syntax.isWhitespace(line.charAt(end - 1))) {
            end--;
        }

        for (int i = start; i < end; i++) {
            char c = line.charAt(i);
            if (!Syntax.isFieldValueChar(c)) {
                throw new ProtocolException(
                        400,
                        c == 0
                                ? "NUL in a field value (RFC 9110 5.5)"
                                : "control character in a field value (RFC 9110 5.5)");
            }
        }

        return new Headers.Field(name, line.substring(start, end));
    }

    private static Head head(
            String method,
            String target,
            Target parsedTarget,
            HttpVersion version,
            Headers headers,
            HttpLimits limits)
            throws ProtocolException {
        var hosts = headers.all("Host");
        if (hosts.size() > 1) {
            throw new ProtocolException(400, "more than one Host field (RFC 9112 3.2)");
        }

        if (hosts.isEmpty() && version == HttpVersion.HTTP_1_1) {
            throw new ProtocolException(400, "HTTP/1.1 request without Host (RFC 9112 3.2)");
        }

        if (!hosts.isEmpty() && !Syntax.isHostAndPort(hosts.getFirst())) {
            throw new ProtocolException(400, "invalid Host field value (RFC 9112 3.2)");
        }

        String host =
                parsedTarget.authority() != null
                        ? parsedTarget.authority()
                        : (hosts.isEmpty() ? "" : hosts.getFirst());
        Framing framing = Framing.NONE;
        long contentLength = 0L;
        var transferEncodings = headers.all("Transfer-Encoding");
        var contentLengths = headers.all("Content-Length");
        if (!transferEncodings.isEmpty()) {
            if (version == HttpVersion.HTTP_1_0) {
                throw new ProtocolException(
                        400, "Transfer-Encoding in an HTTP/1.0 request (RFC 9112 6.1)");
            }

            if (!contentLengths.isEmpty()) {
                throw new ProtocolException(
                        400, "both Transfer-Encoding and Content-Length (RFC 9112 6.1)");
            }

            var codings = listElements(transferEncodings);
            if (codings.isEmpty() || !(codings.getLast()).equalsIgnoreCase("chunked")) {
                throw new ProtocolException(
                        400, "chunked is not the final transfer coding (RFC 9112 6.3)");
            }

            if (codings.size() > 1) {
                throw new ProtocolException(
                        501, "transfer coding other than exactly chunked (RFC 9112 6.1)");
            }

            framing = Framing.CHUNKED;
        } else if (!contentLengths.isEmpty()) {
            if (contentLengths.size() > 1) {
                throw new ProtocolException(
                        400, "more than one Content-Length field (RFC 9112 6.3)");
            }

            contentLength = contentLength(contentLengths.getFirst());
            if (contentLength > limits.maxBodySize()) {
                throw new ProtocolException(
                        413, "Content-Length over maxBodySize (RFC 9110 15.5.14)");
            }

            framing = contentLength == 0L ? Framing.NONE : Framing.LENGTH;
        }

        boolean expectContinue = false;
        if (version == HttpVersion.HTTP_1_1) {
            for (String expectation : listElements(headers.all("Expect"))) {
                if (!expectation.equalsIgnoreCase("100-continue")) {
                    throw new ProtocolException(
                            417, "expectation other than 100-continue (RFC 9110 10.1.1)");
                }

                expectContinue = framing != Framing.NONE;
            }
        }

        boolean closeRequested =
                listElements(headers.all("Connection")).stream()
                        .anyMatch(option -> option.equalsIgnoreCase("close"));
        return new Head(
                method,
                target,
                parsedTarget.path(),
                parsedTarget.query(),
                parsedTarget.authority(),
                host,
                version,
                headers,
                framing,
                contentLength,
                expectContinue,
                closeRequested);
    }

    private static long contentLength(String text) throws ProtocolException {
        if (text.isEmpty()) {
            throw new ProtocolException(400, "empty Content-Length (RFC 9110 8.6)");
        }

        long result = 0L;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Syntax.isDigit(c)) {
                throw new ProtocolException(
                        400, "Content-Length is not only decimal digits (RFC 9110 8.6)");
            }

            if (result > (Long.MAX_VALUE - (c - '0')) / 10L) {
                throw new ProtocolException(
                        400, "Content-Length does not fit in 63 bits (RFC 9110 8.6)");
            }

            result = result * 10L + (c - '0');
        }

        return result;
    }

    private static List<String> listElements(List<String> values) {
        List<String> result = new ArrayList<>();

        for (String value : values) {
            for (String part : value.split(",", -1)) {
                String element = part.strip();
                if (!element.isEmpty()) {
                    result.add(element);
                }
            }
        }

        return result;
    }

    static enum Framing {
        NONE,
        LENGTH,
        CHUNKED;
    }

    record Head(
            String method,
            String target,
            String path,
            String query,
            String authority,
            String host,
            HttpVersion version,
            Headers headers,
            Framing framing,
            long contentLength,
            boolean expectContinue,
            boolean closeRequested) {}

    private record Target(String path, String query, String authority) {}
}
