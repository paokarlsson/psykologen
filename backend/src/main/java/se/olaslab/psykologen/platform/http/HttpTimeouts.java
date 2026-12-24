package se.olaslab.psykologen.platform.http;

import java.time.Duration;
import java.util.Objects;

/** Serverns tidsgränser. */
public record HttpTimeouts(
        Duration headerTimeout,
        Duration idleTimeout,
        Duration readTimeout,
        Duration writeTimeout,
        Duration shutdownTimeout) {
    static final Duration MAX = Duration.ofMillis(2147483647L);
    public static final HttpTimeouts DEFAULT =
            new HttpTimeouts(
                    Duration.ofSeconds(10L),
                    Duration.ofSeconds(60L),
                    Duration.ofSeconds(30L),
                    Duration.ofSeconds(30L),
                    Duration.ofSeconds(30L));

    public HttpTimeouts(
            Duration headerTimeout,
            Duration idleTimeout,
            Duration readTimeout,
            Duration writeTimeout,
            Duration shutdownTimeout) {
        check("headerTimeout", headerTimeout);
        check("idleTimeout", idleTimeout);
        check("readTimeout", readTimeout);
        check("writeTimeout", writeTimeout);
        check("shutdownTimeout", shutdownTimeout);
        this.headerTimeout = headerTimeout;
        this.idleTimeout = idleTimeout;
        this.readTimeout = readTimeout;
        this.writeTimeout = writeTimeout;
        this.shutdownTimeout = shutdownTimeout;
    }

    private static void check(String name, Duration duration) {
        Objects.requireNonNull(duration, name);
        if (duration.compareTo(Duration.ofMillis(1L)) < 0 || duration.compareTo(MAX) > 0) {
            throw new IllegalArgumentException(
                    name + " must be between 1 ms and 2147483647 ms, was " + duration);
        }
    }

    static int millis(Duration duration) {
        return (int) Math.max(1L, Math.min(2147483647L, duration.toMillis()));
    }
}
