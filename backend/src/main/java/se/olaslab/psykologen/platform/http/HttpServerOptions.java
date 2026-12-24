package se.olaslab.psykologen.platform.http;

import java.net.InetAddress;
import java.util.Objects;

/** Adress, port, gränser och tider för {@link HttpServer}. */
public record HttpServerOptions(
        InetAddress address, int port, HttpLimits limits, HttpTimeouts timeouts) {
    public static final HttpServerOptions DEFAULT =
            new HttpServerOptions(
                    InetAddress.getLoopbackAddress(),
                    8080,
                    HttpLimits.DEFAULT,
                    HttpTimeouts.DEFAULT);

    public HttpServerOptions(
            InetAddress address, int port, HttpLimits limits, HttpTimeouts timeouts) {
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(timeouts, "timeouts");
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("port must be between 0 and 65535, was " + port);
        }

        this.address = address;
        this.port = port;
        this.limits = limits;
        this.timeouts = timeouts;
    }

    public HttpServerOptions withAddress(InetAddress address) {
        return new HttpServerOptions(address, port, limits, timeouts);
    }

    public HttpServerOptions withPort(int port) {
        return new HttpServerOptions(address, port, limits, timeouts);
    }
}
