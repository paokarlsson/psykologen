package se.olaslab.psykologen.platform.security.web;

import se.olaslab.psykologen.platform.http.Response;
import se.olaslab.psykologen.platform.web.CacheControl;
import se.olaslab.psykologen.platform.web.ResponseCookie;
import se.olaslab.psykologen.platform.web.ResponseCookie.Builder;
import se.olaslab.psykologen.platform.web.Responses;
import se.olaslab.psykologen.platform.web.WebRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

/** CSRF-skydd med cookien {@code XSRF-TOKEN} och huvudet {@code X-XSRF-TOKEN}. */
public final class Csrf {
    public static final String COOKIE_NAME = "XSRF-TOKEN";
    public static final String HEADER_NAME = "X-XSRF-TOKEN";
    static final int TOKEN_BYTES = 32;
    static final int TOKEN_LENGTH = 43;
    private static final String PLACEHOLDER = "A".repeat(TOKEN_LENGTH);
    private static final Set<String> UNCHECKED = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final Csrf DEFAULT = new Csrf(UnaryOperator.identity());
    private final UnaryOperator<Builder> cookie;

    private Csrf(UnaryOperator<Builder> cookie) {
        this.cookie = cookie;
    }

    public static Csrf cookie() {
        return DEFAULT;
    }

    public Csrf withCookie(UnaryOperator<Builder> cookie) {
        return new Csrf(Objects.requireNonNull(cookie, "cookie"));
    }

    @Override
    public String toString() {
        return "Csrf[cookie XSRF-TOKEN, header X-XSRF-TOKEN]";
    }

    Protection protection(List<String> values) {
        Builder builder = cookie.apply(ResponseCookie.of(COOKIE_NAME, PLACEHOLDER).httpOnly(false));
        if (builder == null) {
            values.add("csrf(...): the cookie function returned null; return the builder it gets");
            return null;
        }

        ResponseCookie template;
        try {
            template = builder.build();
        } catch (IllegalArgumentException e) {
            values.add("csrf(...): the cookie function gives an invalid cookie: " + e.getMessage());
            return null;
        }

        int length = values.size();
        if (!template.name().equals(COOKIE_NAME) || !template.value().equals(PLACEHOLDER)) {
            values.add(
                    "csrf(...): the cookie function must return the builder it gets, with"
                            + " attributes changed (it returned one for the cookie "
                            + template.name()
                            + ")");
        }

        if (template.httpOnly()) {
            values.add(
                    "csrf(...): the cookie function turns HttpOnly on, so the application's"
                            + " JavaScript (Angular) cannot read XSRF-TOKEN; leave httpOnly off");
        }

        if (template.maxAge().filter(Duration::isZero).isPresent()) {
            values.add(
                    "csrf(...): the cookie function sets Max-Age=0, which removes the cookie at"
                            + " once; leave maxAge out for a session cookie");
        }

        return values.size() == length ? new Protection(template) : null;
    }

    static boolean isWellFormed(String token) {
        if (token.length() != TOKEN_LENGTH) {
            return false;
        }

        for (int i = 0; i < TOKEN_LENGTH; i++) {
            char c = token.charAt(i);
            boolean allowed =
                    c >= 'A' && c <= 'Z'
                            || c >= 'a' && c <= 'z'
                            || c >= '0' && c <= '9'
                            || c == '-'
                            || c == '_';
            if (!allowed) {
                return false;
            }
        }

        return true;
    }

    static final class Exchange {
        private final Protection protection;
        private final boolean hasCookie;
        private final boolean allowed;
        private final boolean https;
        private boolean renew;
        private boolean finished;

        private Exchange(Protection protection, boolean hasCookie, boolean allowed, boolean https) {
            this.protection = protection;
            this.hasCookie = hasCookie;
            this.allowed = allowed;
            this.https = https;
        }

        boolean allowed() {
            return allowed;
        }

        synchronized void renew(String what) {
            if (finished) {
                throw new IllegalStateException(
                        "WebSecurity."
                                + what
                                + " was called after the response of the request was built; call it"
                                + " while the request is handled");
            }

            renew = true;
        }

        synchronized Response finish(Response response) {
            finished = true;
            return hasCookie && !renew
                    ? response
                    : CacheControl.withoutSharedCache(
                            Responses.withCookie(response, protection.newCookie(https)));
        }

        synchronized void abandon() {
            finished = true;
        }

        @Override
        public String toString() {
            return "Csrf.Exchange";
        }
    }

    static final class Protection {
        private final ResponseCookie template;
        private final SecureRandom random = new SecureRandom();

        private Protection(ResponseCookie template) {
            this.template = template;
        }

        Exchange begin(WebRequest webRequest) {
            var cookieAll = webRequest.cookieAll(COOKIE_NAME);
            boolean hasCookie = false;

            for (String token : cookieAll) {
                hasCookie |= Csrf.isWellFormed(token);
            }

            return new Exchange(
                    this,
                    hasCookie,
                    Csrf.UNCHECKED.contains(webRequest.method()) || matches(webRequest, cookieAll),
                    webRequest.scheme().equals("https"));
        }

        private static boolean matches(WebRequest webRequest, List<String> values) {
            var all = webRequest.headers().all(HEADER_NAME);
            if (all.size() != 1 || !Csrf.isWellFormed(all.getFirst())) {
                return false;
            }

            byte[] bytes = (all.getFirst()).getBytes(StandardCharsets.US_ASCII);
            boolean result = false;

            for (String text : values) {
                if (Csrf.isWellFormed(text)) {
                    result |=
                            MessageDigest.isEqual(bytes, text.getBytes(StandardCharsets.US_ASCII));
                }
            }

            return result;
        }

        ResponseCookie newCookie(boolean https) {
            Builder sameSite =
                    ResponseCookie.of(COOKIE_NAME, newToken())
                            .path(template.path())
                            .secure(template.secure() || https)
                            .httpOnly(false)
                            .sameSite(template.sameSite());
            if (template.domain().isPresent()) {
                sameSite = sameSite.domain(template.domain().get());
            }

            if (template.maxAge().isPresent()) {
                sameSite = sameSite.maxAge(template.maxAge().get());
            }

            return sameSite.build();
        }

        private String newToken() {
            byte[] bytes = new byte[TOKEN_BYTES];
            random.nextBytes(bytes);
            String encodeToString = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            Arrays.fill(bytes, (byte) 0);
            return encodeToString;
        }

        @Override
        public String toString() {
            return "Csrf.Protection";
        }
    }
}
