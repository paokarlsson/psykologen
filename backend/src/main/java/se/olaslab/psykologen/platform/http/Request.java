package se.olaslab.psykologen.platform.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;

/** Ett HTTP-anrop. Kroppen kan bara läsas medan hanteraren kör. */
public final class Request {
    private final RequestParser.Head head;
    private final BodyStream body;
    private final InetSocketAddress remoteAddress;

    Request(RequestParser.Head head, BodyStream body, InetSocketAddress remoteAddress) {
        this.head = head;
        this.body = body;
        this.remoteAddress = remoteAddress;
    }

    public String method() {
        return head.method();
    }

    public String path() {
        return head.path();
    }

    public String scheme() {
        return "http";
    }

    public InetSocketAddress remoteAddress() {
        return remoteAddress;
    }

    public Headers headers() {
        return head.headers();
    }

    public InputStream body() {
        return body;
    }

    public byte[] bytes() throws IOException {
        return body.readAllBytes();
    }

    @Override
    public String toString() {
        return head.method() + " " + head.target() + " " + head.version().text();
    }
}
