package se.olaslab.psykologen.platform.web;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/** Livslängd, antal och cookie för sessionerna. */
public record SessionOptions(
        Duration idleTimeout,
        int maxSessions,
        String cookieName,
        UnaryOperator<ResponseCookie.Builder> cookie) {
    static final Duration MIN_IDLE_TIMEOUT = Duration.ofSeconds(1L);
    static final Duration MAX_IDLE_TIMEOUT = Duration.ofDays(365L);
    static final int MAX_MAX_SESSIONS = 10000000;
    public static final SessionOptions DEFAULT =
            new SessionOptions(Duration.ofMinutes(30L), 10000, "SESSION", UnaryOperator.identity());

    public SessionOptions(
            Duration idleTimeout,
            int maxSessions,
            String cookieName,
            UnaryOperator<ResponseCookie.Builder> cookie) {
        Objects.requireNonNull(idleTimeout, "idleTimeout");
        Objects.requireNonNull(cookieName, "cookieName");
        Objects.requireNonNull(cookie, "cookie");
        List<String> values = new ArrayList<>();
        if (idleTimeout.compareTo(MIN_IDLE_TIMEOUT) < 0
                || idleTimeout.compareTo(MAX_IDLE_TIMEOUT) > 0) {
            values.add(
                    "idleTimeout must be at least 1 second and at most 365 days, was "
                            + idleTimeout);
        }

        if (maxSessions < 1 || maxSessions > MAX_MAX_SESSIONS) {
            values.add("maxSessions must be between 1 and 10000000, was " + maxSessions);
        }

        if (!Text.isToken(cookieName)) {
            values.add(
                    "cookieName must be a token (RFC 9110 5.6.2), was " + Text.quote(cookieName));
        }

        if (!values.isEmpty()) {
            throw new IllegalArgumentException(String.join("\n", values));
        }

        this.idleTimeout = idleTimeout;
        this.maxSessions = maxSessions;
        this.cookieName = cookieName;
        this.cookie = cookie;
    }

    public SessionOptions withIdleTimeout(Duration idleTimeout) {
        return new SessionOptions(idleTimeout, maxSessions, cookieName, cookie);
    }

    public SessionOptions withCookieName(String cookieName) {
        return new SessionOptions(idleTimeout, maxSessions, cookieName, cookie);
    }

    public SessionOptions withCookie(UnaryOperator<ResponseCookie.Builder> cookie) {
        return new SessionOptions(idleTimeout, maxSessions, cookieName, cookie);
    }
}
