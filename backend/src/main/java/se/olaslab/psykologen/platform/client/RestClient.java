package se.olaslab.psykologen.platform.client;

import se.olaslab.psykologen.platform.json.JsonLimits;

import java.io.IOException;
import java.net.ConnectException;
import java.net.ProtocolException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import javax.net.ssl.SSLException;

/** HTTP-klient för en tjänst, med dess adress, tidsgränser och standardhuvuden. */
public final class RestClient implements AutoCloseable {
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30L);
    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10L);
    public static final int DEFAULT_MAX_RESPONSE_SIZE = 4194304;
    private static final int MAX_QUOTED_LENGTH = 40;
    private final HttpClient http;
    private final URI baseUri;
    private final String base;
    private final List<HeaderRules.Header> defaultHeaders;
    private final Duration timeout;
    private final Duration connectTimeout;
    private final int maxResponseSize;
    private final JsonLimits jsonLimits;
    private final ReentrantReadWriteLock lifecycle = new ReentrantReadWriteLock();
    private volatile boolean closed;

    private RestClient(
            URI baseUri,
            List<HeaderRules.Header> headers,
            Duration timeout,
            Duration connectTimeout,
            int maxResponseSize) {
        this.baseUri = baseUri;
        base = Uris.base(baseUri);
        defaultHeaders = List.copyOf(headers);
        this.timeout = timeout;
        this.connectTimeout = connectTimeout;
        this.maxResponseSize = maxResponseSize;
        jsonLimits = JsonLimits.DEFAULT.withMaxInputSize(maxResponseSize);
        http =
                HttpClient.newBuilder()
                        .version(Version.HTTP_1_1)
                        .followRedirects(Redirect.NEVER)
                        .proxy(HttpClient.Builder.NO_PROXY)
                        .connectTimeout(Duration.ofNanos(nanos(connectTimeout)))
                        .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public RestRequest post(String path) {
        return request("POST", path);
    }

    private RestRequest request(String method, String path) {
        Objects.requireNonNull(path, "path");
        var pathProblem = Uris.pathProblem(path);
        if (pathProblem.isPresent()) {
            throw new IllegalArgumentException(pathProblem.get());
        }

        URI uri;
        try {
            uri = new URI(base + path);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("the path is not a valid URI path");
        }

        return new RestRequest(this, method, uri, null);
    }

    @Override
    public void close() {
        lifecycle.writeLock().lock();

        try {
            if (closed) {
                return;
            }

            closed = true;
        } finally {
            lifecycle.writeLock().unlock();
        }

        http.close();
    }

    @Override
    public String toString() {
        return "RestClient[baseUri "
                + Uris.withoutQuery(baseUri)
                + ", defaultHeaders "
                + defaultHeaders.stream().map(HeaderRules.Header::name).toList()
                + ", timeout "
                + millis(timeout)
                + " ms, connectTimeout "
                + millis(connectTimeout)
                + " ms, maxResponseSize "
                + maxResponseSize
                + (closed ? ", closed" : "")
                + "]";
    }

    List<HeaderRules.Header> defaultHeaders() {
        return defaultHeaders;
    }

    JsonLimits jsonLimits() {
        return jsonLimits;
    }

    Success exchange(RestRequest restRequest) {
        BodyReader.Received received = send(restRequest);
        int status = received.status();
        BodyReader.Body body = received.body();
        boolean success = status >= 200 && status <= 299;

        String problem =
                switch (body.ending()) {
                    case COMPLETE -> success ? null : statusText(status);
                    case CUT -> statusText(status);
                    case TOO_LARGE ->
                            "the response body is larger than maxResponseSize ("
                                    + maxResponseSize
                                    + " bytes); reading stopped there";
                    case DECLARED_TOO_LARGE ->
                            (success
                                            ? "the response body is larger than maxResponseSize"
                                            : statusText(status))
                                    + " (Content-Length "
                                    + declaredLength(received.headers())
                                    + " is over maxResponseSize "
                                    + maxResponseSize
                                    + " bytes; the body was not read)";
                };
        if (problem != null) {
            throw RestClientResponseException.of(
                    restRequest,
                    status,
                    received.headers(),
                    body.bytes(),
                    body.length(),
                    body.cut(),
                    problem,
                    null);
        }

        byte[] bytes =
                body.length() == body.bytes().length
                        ? body.bytes()
                        : Arrays.copyOf(body.bytes(), body.length());
        return new Success(status, received.headers(), bytes);
    }

    private static String declaredLength(HttpHeaders httpHeaders) {
        return Text.limit(
                Text.ascii(httpHeaders.firstValue("Content-Length").orElse("")), MAX_QUOTED_LENGTH);
    }

    private static String statusText(int status) {
        if (status >= 300 && status <= 399) {
            return "a redirect, which is not followed";
        }

        if (status >= 400 && status <= 499) {
            return "a client error";
        }

        return status >= 500 && status <= 599 ? "a server error" : "not a 2xx status";
    }

    private BodyReader.Received send(RestRequest restRequest) {
        if (closed) {
            throw new IllegalStateException("the RestClient is closed");
        }

        String method = restRequest.method();
        URI uri = restRequest.uri();
        if (Thread.currentThread().isInterrupted()) {
            throw new RestClientTransportException(
                    method,
                    uri,
                    "the calling thread is interrupted; nothing was sent",
                    false,
                    new InterruptedException("interrupted before the request was sent"));
        }

        var effectiveHeaders = restRequest.effectiveHeaders();
        HttpRequest.Builder builder =
                HttpRequest.newBuilder(uri)
                        .method(
                                method,
                                restRequest.body() == null
                                        ? BodyPublishers.noBody()
                                        : BodyPublishers.ofByteArray(restRequest.body()));

        for (HeaderRules.Header effectiveHeader : effectiveHeaders) {
            builder.header(effectiveHeader.name(), effectiveHeader.value());
        }

        BodyReader bodyReader = new BodyReader(maxResponseSize);
        HttpRequest httpRequest = builder.build();
        lifecycle.readLock().lock();

        CompletableFuture<HttpResponse<BodyReader.Body>> completableFuture;
        try {
            if (closed) {
                throw new IllegalStateException("the RestClient is closed");
            }

            completableFuture = http.sendAsync(httpRequest, bodyReader);
        } finally {
            lifecycle.readLock().unlock();
        }

        try {
            HttpResponse<BodyReader.Body> httpResponse =
                    completableFuture.get(nanos(timeout), TimeUnit.NANOSECONDS);
            return new BodyReader.Received(
                    httpResponse.statusCode(), httpResponse.headers(), httpResponse.body());
        } catch (TimeoutException e) {
            abort(completableFuture, bodyReader);
            throw new RestClientTransportException(
                    method, uri, "timed out after " + millis(timeout) + " ms", true, null);
        } catch (InterruptedException interruptedException) {
            abort(completableFuture, bodyReader);
            Thread.currentThread().interrupt();
            throw new RestClientTransportException(
                    method,
                    uri,
                    "interrupted while waiting for the response",
                    false,
                    interruptedException);
        } catch (CancellationException | ExecutionException e) {
            abort(completableFuture, bodyReader);
            var refusedUnread = bodyReader.refusedUnread();
            if (refusedUnread.isPresent()) {
                return refusedUnread.get();
            }

            var cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
            throw transportFailure(method, uri, cause, restRequest.secrets());
        }
    }

    private static void abort(CompletableFuture<?> completableFuture, BodyReader bodyReader) {
        bodyReader.abort();
        completableFuture.cancel(true);
    }

    private RestClientTransportException transportFailure(
            String method, URI uri, Throwable cause, List<String> values) {
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }

        if (cause instanceof Error error) {
            throw error;
        }

        boolean textIsSafe = Causes.textIsSafe(cause, values);
        var safeCause = textIsSafe ? cause : Causes.withoutText(cause);

        String what =
                switch (cause) {
                    case HttpConnectTimeoutException httpConnectTimeoutException ->
                            "connect timed out after " + millis(connectTimeout) + " ms";
                    case HttpTimeoutException httpTimeoutException -> "timed out";
                    case ConnectException connectException -> "could not connect";
                    case SSLException sslException -> "TLS failed";
                    case ProtocolException protocolException ->
                            "the response is not valid HTTP/1.1";
                    case IOException ioException -> "the connection failed";
                    case CancellationException cancellationException -> "the request was cancelled";
                    default -> "the request failed";
                };
        return new RestClientTransportException(
                method,
                uri,
                what + " (" + Causes.describe(cause, textIsSafe) + ")",
                cause instanceof HttpTimeoutException,
                safeCause);
    }

    static long nanos(Duration duration) {
        try {
            return duration.toNanos();
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    private static long millis(Duration duration) {
        return nanos(duration) / 1000000L;
    }

    public static final class Builder {
        private URI baseUri;
        private final List<HeaderRules.Header> defaultHeaders = new ArrayList<>();
        private Duration timeout = RestClient.DEFAULT_TIMEOUT;
        private Duration connectTimeout = RestClient.DEFAULT_CONNECT_TIMEOUT;
        private int maxResponseSize = DEFAULT_MAX_RESPONSE_SIZE;

        private Builder() {}

        public Builder baseUri(URI baseUri) {
            this.baseUri = Objects.requireNonNull(baseUri, "baseUri");
            return this;
        }

        public Builder defaultHeader(String name, String value) {
            defaultHeaders.add(
                    new HeaderRules.Header(
                            Objects.requireNonNull(name, "name"),
                            Objects.requireNonNull(value, "value")));
            return this;
        }

        public Builder timeout(Duration timeout) {
            this.timeout = Objects.requireNonNull(timeout, "timeout");
            return this;
        }

        public RestClient build() {
            List<CharSequence> values = new ArrayList<>();
            if (baseUri == null) {
                values.add("baseUri is missing");
            } else {
                values.addAll(Uris.baseProblems(baseUri));
            }

            List<HeaderRules.Header> headers = new ArrayList<>();

            for (HeaderRules.Header defaultHeader : defaultHeaders) {
                var problem = HeaderRules.problem(defaultHeader.name(), defaultHeader.value());
                if (problem.isPresent()) {
                    values.add("defaultHeader: " + problem.get());
                } else {
                    var first =
                            headers.stream()
                                    .filter(
                                            header ->
                                                    HeaderRules.sameName(
                                                            header.name(), defaultHeader.name()))
                                    .findFirst();
                    if (first.isPresent()) {
                        values.add(
                                "defaultHeader: header "
                                        + defaultHeader.name()
                                        + " is given twice (first as "
                                        + (first.get()).name()
                                        + ")");
                    } else {
                        headers.add(defaultHeader);
                    }
                }
            }

            if (timeout.isZero() || timeout.isNegative()) {
                values.add("timeout must be positive, was " + timeout);
            }

            if (connectTimeout.isZero() || connectTimeout.isNegative()) {
                values.add("connectTimeout must be positive, was " + connectTimeout);
            }

            if (maxResponseSize < 1) {
                values.add("maxResponseSize must be at least 1 byte, was " + maxResponseSize);
            }

            if (!values.isEmpty()) {
                throw new IllegalArgumentException(String.join("\n", values));
            }

            return new RestClient(baseUri, headers, timeout, connectTimeout, maxResponseSize);
        }
    }

    record Success(int status, HttpHeaders headers, byte[] body) {}
}
