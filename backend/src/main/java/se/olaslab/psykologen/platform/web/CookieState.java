package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Headers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Anropets cookies, tolkade första gången de behövs. */
final class CookieState {
    static final int MAX_COOKIES = 200;
    private final Headers headers;
    private Map<String, List<String>> cookies;
    private WebException failure;

    CookieState(Headers headers) {
        this.headers = headers;
    }

    synchronized Map<String, List<String>> cookies() {
        if (cookies == null && failure == null) {
            try {
                cookies = parse(headers.all("Cookie"));
            } catch (WebException e) {
                failure = e;
            }
        }

        if (failure != null) {
            throw new WebException(
                    failure.status(), failure.title(), failure.detail().orElse(null));
        }

        return cookies;
    }

    static Map<String, List<String>> parse(List<String> values) {
        LinkedHashMap<String, List<String>> map = new LinkedHashMap<>();
        int cookieCount = 0;

        for (String header : values) {
            int pos = 0;

            while (pos <= header.length()) {
                int end = header.indexOf(';', pos);
                if (end < 0) {
                    end = header.length();
                }

                String pair = trim(header, pos, end);
                pos = end + 1;
                int equalsSign = pair.indexOf('=');
                if (equalsSign >= 0) {
                    String name = pair.substring(0, equalsSign);
                    String value = pair.substring(equalsSign + 1);
                    if (Text.isToken(name) && isCookieValue(value)) {
                        if (++cookieCount > MAX_COOKIES) {
                            throw new WebException(
                                    400, "Bad Request", "The request has more than 200 cookies.");
                        }

                        map.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
                    }
                }
            }
        }

        LinkedHashMap<String, List<String>> result = new LinkedHashMap<>();
        map.forEach((name, cookieValues) -> result.put(name, List.copyOf(cookieValues)));
        return Collections.unmodifiableSequencedMap(result);
    }

    private static String trim(String text, int start, int end) {
        while (start < end && isBlank(text.charAt(start))) {
            start++;
        }

        while (end > start && isBlank(text.charAt(end - 1))) {
            end--;
        }

        return text.substring(start, end);
    }

    private static boolean isBlank(char c) {
        return c == ' ' || c == '\t';
    }

    static boolean isCookieValue(String text) {
        int start = 0;
        int end = text.length();
        if (end >= 2 && text.charAt(0) == '"' && text.charAt(end - 1) == '"') {
            start = 1;
            end--;
        }

        for (int i = start; i < end; i++) {
            if (!isCookieOctet(text.charAt(i))) {
                return false;
            }
        }

        return true;
    }

    static boolean isCookieOctet(char c) {
        return c >= '!' && c <= '~' && c != '"' && c != ',' && c != ';' && c != '\\';
    }
}
