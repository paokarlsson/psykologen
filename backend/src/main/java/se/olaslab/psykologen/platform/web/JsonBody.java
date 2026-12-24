package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Headers;
import se.olaslab.psykologen.platform.json.Json;
import se.olaslab.psykologen.platform.json.JsonLimits;
import se.olaslab.psykologen.platform.json.JsonParseException;
import se.olaslab.psykologen.platform.json.JsonValue;
import se.olaslab.psykologen.platform.json.codec.JsonCodec;
import se.olaslab.psykologen.platform.json.codec.JsonMappingException;
import se.olaslab.psykologen.platform.json.codec.JsonProblem;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Läser anropets kropp som JSON och gör fel till felsvar. */
final class JsonBody {
    private static final Headers ACCEPT_JSON = Headers.of("Accept", "application/json");
    private static final Headers ACCEPT_IDENTITY =
            Headers.of("Accept", "application/json", "Accept-Encoding", "identity");

    private JsonBody() {}

    static <T> T read(Headers headers, InputStream in, JsonCodec<T> codec, JsonLimits limits)
            throws IOException {
        checkEncoding(headers);
        checkContentType(headers);
        LimitedInput input = new LimitedInput(in, limits.maxInputSize());

        JsonValue json;
        try {
            json = Json.parse(input, limits);
        } catch (JsonParseException e) {
            if (input.exceeded()) {
                throw tooLarge(limits);
            }

            if (input.count() == 0L) {
                throw new WebException(400, "Request body is required");
            }

            throw new WebException(
                    400,
                    "Request body is not valid JSON: line "
                            + e.line()
                            + ", column "
                            + e.column()
                            + ": "
                            + withoutExcerpts(e.description()));
        }

        if (input.exceeded()) {
            throw tooLarge(limits);
        }

        try {
            return codec.decode(json);
        } catch (JsonMappingException e) {
            throw invalid(e);
        }
    }

    static void checkEncoding(Headers headers) {
        checkEncoding(headers, ACCEPT_IDENTITY);
    }

    static void checkEncoding(Headers headers, Headers responseHeaders) {
        for (String header : headers.all("Content-Encoding")) {
            for (String part : header.split(",", -1)) {
                String coding = part.strip();
                if (!coding.isEmpty() && !coding.equalsIgnoreCase("identity")) {
                    throw new WebException(
                            415,
                            null,
                            "Content-Encoding "
                                    + Text.quote(coding)
                                    + " is not supported; send the body without content coding.",
                            responseHeaders);
                }
            }
        }
    }

    static void checkContentType(Headers headers) {
        var all = headers.all("Content-Type");
        if (all.isEmpty()) {
            throw unsupported("Content-Type is missing; send application/json.");
        }

        MediaType mediaType = single(all, JsonBody::unsupported);
        if (!mediaType.isJson()) {
            throw unsupported(
                    "Content-Type "
                            + Text.quote(mediaType.toString())
                            + " is not JSON; send application/json.");
        }

        var charset = mediaType.charset();
        if (charset.isPresent() && !(charset.get()).equals("utf-8")) {
            throw unsupported(
                    "charset "
                            + Text.quote(charset.get())
                            + " is not supported; JSON is UTF-8 (RFC 8259 section 8.1).");
        }
    }

    static Optional<MediaType> contentType(Headers headers) {
        var all = headers.all("Content-Type");
        return all.isEmpty()
                ? Optional.empty()
                : Optional.of(single(all, detail -> new WebException(415, detail)));
    }

    static MediaType single(List<String> values, Function<String, WebException> error) {
        if (values.size() > 1) {
            throw error.apply("Content-Type is given " + values.size() + " times; send it once.");
        }

        try {
            return MediaType.parse(values.getFirst());
        } catch (IllegalArgumentException e) {
            throw error.apply("Invalid Content-Type: " + e.getMessage() + ".");
        }
    }

    private static WebException unsupported(String detail) {
        return new WebException(415, null, detail, ACCEPT_JSON);
    }

    private static WebException tooLarge(JsonLimits limits) {
        return new WebException(
                413, "Request body is larger than " + limits.maxInputSize() + " bytes.");
    }

    private static WebException invalid(JsonMappingException e) {
        int problemCount = e.problemCount();
        var problems = e.problems();
        var listed = problems.subList(0, Math.min(problems.size(), Math.min(problemCount, 100)));
        List<Problem.FieldError> errors = new ArrayList<>(listed.size());

        for (JsonProblem problem : listed) {
            errors.add(new Problem.FieldError(problem.path(), problem.message()));
        }

        String detail =
                "Request body has "
                        + problemCount
                        + (problemCount == 1 ? " problem." : " problems.")
                        + (problemCount > errors.size()
                                ? " The first " + errors.size() + " are listed."
                                : "");
        return new WebException(400, null, detail, Headers.EMPTY, errors);
    }

    static String withoutExcerpts(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int length = text.length();
        int pos = 0;

        while (pos < length) {
            char c = text.charAt(pos);
            if (c == '\'' && pos + 2 < length && text.charAt(pos + 2) == '\'') {
                out.append(text, pos, pos + 3);
                pos += 3;
            } else if (c != '"') {
                out.append(c);
                pos++;
            } else {
                int closing = pos + 1;

                while (closing < length && text.charAt(closing) != '"') {
                    closing += text.charAt(closing) == '\\' ? 2 : 1;
                }

                if (closing >= length) {
                    out.append("\"...\"");
                    break;
                }

                out.append(closing - pos - 1 <= 1 ? text.substring(pos, closing + 1) : "\"...\"");
                pos = closing + 1;
            }
        }

        return out.toString();
    }

    static final class LimitedInput extends InputStream {
        private final InputStream in;
        private final long max;
        private long count;

        LimitedInput(InputStream in, long max) {
            this.in = in;
            this.max = max;
        }

        long count() {
            return count;
        }

        boolean exceeded() {
            return count > max;
        }

        @Override
        public int read() throws IOException {
            if (exceeded()) {
                return -1;
            }

            int remaining = in.read();
            if (remaining >= 0) {
                count++;
            }

            return remaining;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            if (length == 0) {
                return 0;
            }

            if (exceeded()) {
                return -1;
            }

            long remaining = max - this.count;
            int toRead = remaining >= length ? length : (int) remaining + 1;
            int count = in.read(bytes, offset, toRead);
            if (count > 0) {
                this.count += count;
            }

            return count;
        }
    }
}
