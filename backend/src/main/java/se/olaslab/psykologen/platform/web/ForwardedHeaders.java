package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Request;
import se.olaslab.psykologen.platform.http.Response;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.InetAddress;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tar schema och klientadress från {@code X-Forwarded-*}, men bara från betrodda proxyer. */
public final class ForwardedHeaders implements Filter {
    static final String PROTO = "X-Forwarded-Proto";
    static final String FOR = "X-Forwarded-For";
    private static final String INVALID_PROTO =
            "The X-Forwarded-Proto header from a trusted proxy is not one field with a valid"
                    + " scheme.";
    private static final String INVALID_FOR =
            "The X-Forwarded-For header from a trusted proxy has an element that is not an IP"
                    + " address.";
    private final TrustedProxies proxies;
    private final Logger log;
    private final AtomicBoolean warned = new AtomicBoolean();

    private ForwardedHeaders(TrustedProxies proxies, Logger log) {
        this.proxies = proxies;
        this.log = log;
    }

    public static ForwardedHeaders trusting(TrustedProxies proxies) {
        return trusting(proxies, System.getLogger("se.olaslab.psykologen.platform.web"));
    }

    static ForwardedHeaders trusting(TrustedProxies proxies, Logger log) {
        return new ForwardedHeaders(
                Objects.requireNonNull(proxies, "proxies"), Objects.requireNonNull(log, "log"));
    }

    @Override
    public Response filter(WebRequest request, Filter.Chain chain) throws Exception {
        Request connection = request.http();
        InetAddress address = connection.remoteAddress().getAddress();
        if (!proxies.trusts(address)) {
            warnOnce(connection, address);
            return chain.proceed(request);
        }

        String scheme = scheme(connection);
        InetAddress client = client(connection.headers().all(FOR), address);
        return chain.proceed(request.withClient(scheme, client));
    }

    private void warnOnce(Request request, InetAddress address) {
        if (!warned.get()) {
            boolean forwarded =
                    request.headers().contains(PROTO) || request.headers().contains(FOR);
            if (forwarded && warned.compareAndSet(false, true)) {
                log.log(Level.WARNING, warning(address));
            }
        }
    }

    static String warning(InetAddress address) {
        return "X-Forwarded-Proto or X-Forwarded-For from "
                + IpLiteral.format(address.getAddress())
                + " ignored: ForwardedHeaders does not trust this sender, so the request keeps the"
                + " connection's scheme and address (behind a TLS proxy the scheme is then http,"
                + " and a cookie that follows the scheme gets no Secure). If the sender is the"
                + " proxy, trust its address in TrustedProxies. Logged once per filter.";
    }

    private static String scheme(Request request) {
        var all = request.headers().all(PROTO);
        if (all.isEmpty()) {
            return request.scheme();
        }

        if (all.size() == 1) {
            String value = all.getFirst();
            int start = start(value, 0, value.length());
            int end = end(value, start, value.length());
            if (asciiEqualsIgnoreCase(value, start, end, "https")) {
                return "https";
            }

            if (asciiEqualsIgnoreCase(value, start, end, "http")) {
                return "http";
            }
        }

        throw new WebException(400, INVALID_PROTO);
    }

    private InetAddress client(List<String> values, InetAddress address) {
        InetAddress result = address;

        for (int i = values.size() - 1; i >= 0; i--) {
            String header = values.get(i);
            int elementEnd = header.length();

            while (elementEnd >= 0) {
                int comma = header.lastIndexOf(',', elementEnd - 1);
                int start = start(header, comma + 1, elementEnd);
                int end = end(header, start, elementEnd);
                elementEnd = comma;
                if (start != end) {
                    InetAddress hop = IpLiteral.address(header.substring(start, end));
                    if (hop == null) {
                        throw new WebException(400, INVALID_FOR);
                    }

                    result = hop;
                    if (!proxies.trusts(hop)) {
                        return hop;
                    }
                }
            }
        }

        return result;
    }

    private static int start(String text, int start, int end) {
        while (start < end && isSpace(text.charAt(start))) {
            start++;
        }

        return start;
    }

    private static int end(String text, int start, int end) {
        while (end > start && isSpace(text.charAt(end - 1))) {
            end--;
        }

        return end;
    }

    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t';
    }

    private static boolean asciiEqualsIgnoreCase(String text, int start, int end, String expected) {
        if (end - start != expected.length()) {
            return false;
        }

        for (int i = 0; i < expected.length(); i++) {
            char c = text.charAt(start + i);
            char lower = c >= 'A' && c <= 'Z' ? (char) (c + ' ') : c;
            if (lower != expected.charAt(i)) {
                return false;
            }
        }

        return true;
    }

    @Override
    public String toString() {
        return "ForwardedHeaders[" + proxies + "]";
    }
}
