package se.olaslab.psykologen.platform.web;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/** En cookie i ett svar, med kontrollerade attribut. */
public final class ResponseCookie {
    private final String name;
    private final String value;
    private final String path;
    private final String domain;
    private final Duration maxAge;
    private final boolean secure;
    private final boolean httpOnly;
    private final SameSite sameSite;
    private final String headerValue;

    private ResponseCookie(Builder builder) {
        name = builder.name;
        value = builder.value;
        path = builder.path;
        domain = builder.domain;
        maxAge = builder.maxAge;
        secure = builder.secure;
        httpOnly = builder.httpOnly;
        sameSite = builder.sameSite;
        StringBuilder out =
                new StringBuilder(name).append('=').append(value).append("; Path=").append(path);
        if (domain != null) {
            out.append("; Domain=").append(domain);
        }

        if (maxAge != null) {
            out.append("; Max-Age=").append(maxAge.getSeconds());
        }

        if (secure) {
            out.append("; Secure");
        }

        if (httpOnly) {
            out.append("; HttpOnly");
        }

        headerValue = out.append("; SameSite=").append(sameSite.text()).toString();
    }

    public static Builder of(String name, String value) {
        return new Builder(
                Objects.requireNonNull(name, "name"),
                Objects.requireNonNull(value, "value"),
                "/",
                null,
                null,
                false,
                true,
                SameSite.LAX,
                false);
    }

    public String name() {
        return name;
    }

    public String value() {
        return value;
    }

    public String path() {
        return path;
    }

    public Optional<String> domain() {
        return Optional.ofNullable(domain);
    }

    public Optional<Duration> maxAge() {
        return Optional.ofNullable(maxAge);
    }

    public boolean secure() {
        return secure;
    }

    public boolean httpOnly() {
        return httpOnly;
    }

    public SameSite sameSite() {
        return sameSite;
    }

    public String headerValue() {
        return headerValue;
    }

    @Override
    public String toString() {
        return headerValue;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ResponseCookie responseCookie
                && responseCookie.headerValue.equals(headerValue);
    }

    @Override
    public int hashCode() {
        return headerValue.hashCode();
    }

    public static final class Builder {
        private final String name;
        private final String value;
        private final String path;
        private final String domain;
        private final Duration maxAge;
        private final boolean secure;
        private final boolean httpOnly;
        private final SameSite sameSite;
        private final boolean expiring;

        private Builder(
                String name,
                String value,
                String path,
                String domain,
                Duration maxAge,
                boolean secure,
                boolean httpOnly,
                SameSite sameSite,
                boolean expiring) {
            this.name = name;
            this.value = value;
            this.path = path;
            this.domain = domain;
            this.maxAge = maxAge;
            this.secure = secure;
            this.httpOnly = httpOnly;
            this.sameSite = sameSite;
            this.expiring = expiring;
        }

        public Builder path(String path) {
            return new Builder(
                    name,
                    value,
                    Objects.requireNonNull(path, "path"),
                    domain,
                    maxAge,
                    secure,
                    httpOnly,
                    sameSite,
                    expiring);
        }

        public Builder domain(String domain) {
            return new Builder(
                    name,
                    value,
                    path,
                    Objects.requireNonNull(domain, "domain"),
                    maxAge,
                    secure,
                    httpOnly,
                    sameSite,
                    expiring);
        }

        public Builder maxAge(Duration maxAge) {
            Objects.requireNonNull(maxAge, "maxAge");
            if (expiring) {
                throw new IllegalStateException(
                        "ResponseCookie.expire always has Max-Age=0; use ResponseCookie.of for"
                                + " another lifetime");
            }

            return new Builder(
                    name, value, path, domain, maxAge, secure, httpOnly, sameSite, false);
        }

        public Builder secure(boolean secure) {
            return new Builder(
                    name, value, path, domain, maxAge, secure, httpOnly, sameSite, expiring);
        }

        public Builder httpOnly(boolean httpOnly) {
            return new Builder(
                    name, value, path, domain, maxAge, secure, httpOnly, sameSite, expiring);
        }

        public Builder sameSite(SameSite sameSite) {
            return new Builder(
                    name,
                    value,
                    path,
                    domain,
                    maxAge,
                    secure,
                    httpOnly,
                    Objects.requireNonNull(sameSite, "sameSite"),
                    expiring);
        }

        public ResponseCookie build() {
            if (!Text.isToken(name)) {
                throw new IllegalArgumentException(
                        "cookie name " + Text.quote(name) + " is not a token (RFC 9110 5.6.2)");
            }

            if (!CookieState.isCookieValue(value)) {
                throw new IllegalArgumentException(
                        "cookie "
                                + Text.quote(name)
                                + ": the value "
                                + Text.quote(value)
                                + " is not cookie-octets (RFC 6265 4.1.1: visible US-ASCII without"
                                + " '\"', ',', ';' and '\\')");
            }

            if (!isPath(path)) {
                throw new IllegalArgumentException(
                        "cookie "
                                + Text.quote(name)
                                + ": the path "
                                + Text.quote(path)
                                + " must start with / and hold only US-ASCII without control"
                                + " characters and ';'");
            }

            String domain =
                    this.domain == null
                            ? null
                            : (this.domain.startsWith(".")
                                    ? this.domain.substring(1)
                                    : this.domain);
            if (domain != null && !isDomain(domain)) {
                throw new IllegalArgumentException(
                        "cookie "
                                + Text.quote(name)
                                + ": the domain "
                                + Text.quote(this.domain)
                                + " is not letters, digits and hyphens in labels separated by"
                                + " dots");
            }

            if (maxAge != null && maxAge.isNegative()) {
                throw new IllegalArgumentException(
                        "cookie " + Text.quote(name) + ": maxAge must not be negative");
            }

            if (maxAge != null && maxAge.getNano() != 0) {
                throw new IllegalArgumentException(
                        "cookie "
                                + Text.quote(name)
                                + ": maxAge must be whole seconds (Max-Age has no fractions)");
            }

            if (sameSite == SameSite.NONE && !secure) {
                throw new IllegalArgumentException(
                        "cookie " + Text.quote(name) + ": SameSite=None needs Secure");
            }

            if (name.startsWith("__Secure-") && !secure) {
                throw new IllegalArgumentException(
                        "cookie " + Text.quote(name) + ": the __Secure- prefix needs Secure");
            }

            if (name.startsWith("__Host-")) {
                if (!secure) {
                    throw new IllegalArgumentException(
                            "cookie " + Text.quote(name) + ": the __Host- prefix needs Secure");
                }

                if (!path.equals("/")) {
                    throw new IllegalArgumentException(
                            "cookie " + Text.quote(name) + ": the __Host- prefix needs Path=/");
                }

                if (domain != null) {
                    throw new IllegalArgumentException(
                            "cookie " + Text.quote(name) + ": the __Host- prefix allows no Domain");
                }
            }

            return new ResponseCookie(
                    new Builder(
                            name, value, path, domain, maxAge, secure, httpOnly, sameSite,
                            expiring));
        }

        private static boolean isPath(String path) {
            if (path.isEmpty() || path.charAt(0) != '/') {
                return false;
            }

            for (int i = 0; i < path.length(); i++) {
                char c = path.charAt(i);
                if (c < ' ' || c >= 127 || c == ';') {
                    return false;
                }
            }

            return true;
        }

        private static boolean isDomain(String domain) {
            if (domain.isEmpty() || domain.length() > 253) {
                return false;
            }

            for (String part : domain.split("\\.", -1)) {
                if (part.isEmpty()
                        || part.length() > 63
                        || part.startsWith("-")
                        || part.endsWith("-")) {
                    return false;
                }

                for (int i = 0; i < part.length(); i++) {
                    char c = part.charAt(i);
                    boolean letterOrDigit =
                            c >= 'a' && c <= 'z'
                                    || c >= 'A' && c <= 'Z'
                                    || c >= '0' && c <= '9'
                                    || c == '-';
                    if (!letterOrDigit) {
                        return false;
                    }
                }
            }

            return true;
        }
    }

    public static enum SameSite {
        STRICT("Strict"),
        LAX("Lax"),
        NONE("None");

        private final String text;

        private SameSite(String value) {
            text = value;
        }

        public String text() {
            return text;
        }
    }
}
