package se.olaslab.psykologen.platform.client;

import java.net.http.HttpHeaders;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.ResponseInfo;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow.Subscription;
import java.util.function.Consumer;

/** Läser svarets kropp till minnet, men högst så många byte som klienten tillåter. */
final class BodyReader implements BodyHandler<BodyReader.Body> {
    private static final int INITIAL_MAX = 65536;
    private static final int INITIAL_UNKNOWN = 8192;
    private static final int INITIAL_MIN = 16;
    private final int maxResponseSize;
    private volatile Collector collector;
    private volatile boolean aborted;

    BodyReader(int maxResponseSize) {
        this.maxResponseSize = maxResponseSize;
    }

    @Override
    public BodySubscriber<Body> apply(ResponseInfo response) {
        int statusCode = response.statusCode();
        boolean success = statusCode >= 200 && statusCode <= 299;
        int limit = success ? maxResponseSize : Math.min(INITIAL_UNKNOWN, maxResponseSize);
        Collector collector =
                new Collector(response, limit, success, contentLength(response.headers()));
        this.collector = collector;
        if (aborted) {
            collector.abort();
        }

        return collector;
    }

    void abort() {
        aborted = true;
        Collector collector = this.collector;
        if (collector != null) {
            collector.abort();
        }
    }

    Optional<Received> refusedUnread() {
        Collector collector = this.collector;
        return collector != null && collector.declared > maxResponseSize
                ? Optional.of(
                        new Received(
                                collector.info.statusCode(),
                                collector.info.headers(),
                                new Body(
                                        new byte[0],
                                        0,
                                        Ending.DECLARED_TOO_LARGE,
                                        collector.declared)))
                : Optional.empty();
    }

    private static long contentLength(HttpHeaders httpHeaders) {
        var allValues = httpHeaders.allValues("Content-Length");
        if (allValues.size() != 1) {
            return -1L;
        }

        String text = allValues.getFirst();
        if (!text.isEmpty() && text.chars().allMatch(length -> length >= 48 && length <= 57)) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException e) {
                return Long.MAX_VALUE;
            }
        }

        return -1L;
    }

    record Body(byte[] bytes, int length, Ending ending, long declared) {
        boolean cut() {
            return ending == Ending.TOO_LARGE || ending == Ending.CUT;
        }
    }

    private final class Collector implements BodySubscriber<Body> {
        private final ResponseInfo info;
        private final int limit;
        private final boolean success;
        private final long declared;
        private final CompletableFuture<Body> result;
        private Subscription subscription;
        private boolean done;
        private byte[] bytes;
        private int length;

        Collector(ResponseInfo response, int limit, boolean success, long declared) {
            result = new CompletableFuture<>();
            info = response;
            this.limit = limit;
            this.success = success;
            this.declared = declared;
            long initialSize =
                    declared >= 0L
                            ? Math.min(declared, (long) limit)
                            : Math.min(limit, INITIAL_UNKNOWN);
            bytes = new byte[(int) Math.max(INITIAL_MIN, Math.min(initialSize, INITIAL_MAX))];
        }

        @Override
        public CompletionStage<Body> getBody() {
            return result;
        }

        @Override
        public void onSubscribe(Subscription subscription) {
            boolean done;
            synchronized (this) {
                done = this.done;
                if (!this.done) {
                    this.subscription = subscription;
                }
            }

            if (done) {
                subscription.cancel();
            } else if (declared > BodyReader.this.maxResponseSize) {
                finish(Ending.DECLARED_TOO_LARGE);
            } else {
                subscription.request(Long.MAX_VALUE);
            }
        }

        public void onNext(List<ByteBuffer> byteBuffers) {
            synchronized (this) {
                if (done) {
                    return;
                }
            }

            for (ByteBuffer byteBuffer : byteBuffers) {
                int count = Math.min(limit - length, byteBuffer.remaining());
                if (count > 0) {
                    ensureCapacity(length + count);
                    byteBuffer.get(bytes, length, count);
                    length += count;
                }

                if (byteBuffer.hasRemaining()) {
                    finish(success ? Ending.TOO_LARGE : Ending.CUT);
                    return;
                }
            }

            if (!success && length == limit) {
                finish(Ending.CUT);
            }
        }

        @Override
        public void onError(Throwable e) {
            end(completableFuture -> completableFuture.completeExceptionally(e), false);
        }

        @Override
        public void onComplete() {
            end(
                    completableFuture ->
                            completableFuture.complete(
                                    new Body(bytes, length, Ending.COMPLETE, declared)),
                    false);
        }

        private void finish(Ending ending) {
            end(
                    completableFuture ->
                            completableFuture.complete(new Body(bytes, length, ending, declared)),
                    true);
        }

        void abort() {
            end(completableFuture -> completableFuture.cancel(false), true);
        }

        private void end(Consumer<CompletableFuture<Body>> completion, boolean cancel) {
            Subscription subscription;
            synchronized (this) {
                if (done) {
                    return;
                }

                done = true;
                subscription = this.subscription;
                this.subscription = null;
            }

            completion.accept(result);
            if (cancel && subscription != null) {
                subscription.cancel();
            }
        }

        private void ensureCapacity(int needed) {
            if (needed > bytes.length) {
                long grown = Math.max(bytes.length * 2L, (long) needed);
                bytes = Arrays.copyOf(bytes, (int) Math.min(grown, (long) limit));
            }
        }
    }

    static enum Ending {
        COMPLETE,
        TOO_LARGE,
        DECLARED_TOO_LARGE,
        CUT;
    }

    record Received(int status, HttpHeaders headers, Body body) {}
}
