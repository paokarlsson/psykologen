package se.olaslab.psykologen.platform.http;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * HTTP/1.1-server med en virtuell tråd per anslutning. {@link #close} låter pågående anrop bli
 * klara.
 */
public final class HttpServer implements AutoCloseable {
    static final int BACKLOG = 1024;
    static final long ABORT_GRACE_NANOS = 1_000_000_000L;
    private final HttpServerOptions options;
    private final Handler handler;
    private final Logger log;
    private final ServerSocket serverSocket;
    private final Semaphore permits;
    private final Set<Connection> connections = ConcurrentHashMap.newKeySet();
    private final AtomicLong connectionIds = new AtomicLong();
    private final Thread acceptor;
    private final Thread guard;
    private final Thread keeper;
    private final AtomicBoolean closing = new AtomicBoolean();
    private final CountDownLatch closed = new CountDownLatch(1);
    private volatile long shutdownDeadline;
    private volatile boolean guardStopped;

    private HttpServer(HttpServerOptions options, Handler handler, Logger log) throws IOException {
        this.options = options;
        this.handler = handler;
        this.log = log;
        permits = new Semaphore(options.limits().maxConnections());
        serverSocket = new ServerSocket();

        try {
            serverSocket.bind(new InetSocketAddress(options.address(), options.port()), BACKLOG);
        } catch (RuntimeException | IOException e) {
            serverSocket.close();
            throw e;
        }

        int localPort = serverSocket.getLocalPort();
        acceptor =
                Thread.ofPlatform()
                        .name("http-acceptor-" + localPort)
                        .daemon(true)
                        .unstarted(this::accept);
        keeper =
                Thread.ofPlatform()
                        .name("http-keeper-" + localPort)
                        .daemon(false)
                        .unstarted(this::keepJvmAlive);
        guard =
                Thread.ofVirtual()
                        .name("http-write-guard-" + localPort)
                        .unstarted(this::guardWrites);
    }

    public static HttpServer start(HttpServerOptions options, Handler handler) throws IOException {
        return start(options, handler, System.getLogger("se.olaslab.psykologen.platform.http"));
    }

    static HttpServer start(HttpServerOptions options, Handler handler, Logger log)
            throws IOException {
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(handler, "handler");
        Objects.requireNonNull(log, "log");
        HttpServer result = new HttpServer(options, handler, log);

        try {
            result.keeper.start();
            result.guard.start();
            result.acceptor.start();
        } catch (Error | RuntimeException e) {
            result.close();
            throw e;
        }

        if (log.isLoggable(Level.INFO)) {
            log.log(Level.INFO, "listening on " + result.serverSocket.getLocalSocketAddress());
        }

        return result;
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    HttpServerOptions options() {
        return options;
    }

    Handler handler() {
        return handler;
    }

    Logger log() {
        return log;
    }

    boolean closing() {
        return closing.get();
    }

    long shutdownDeadline() {
        return shutdownDeadline;
    }

    private void accept() {
        while (!closing.get()) {
            try {
                permits.acquire();
            } catch (InterruptedException e) {
                return;
            }

            Socket socket;
            try {
                socket = serverSocket.accept();
            } catch (RuntimeException | Error | IOException e) {
                permits.release();
                if (closing.get()) {
                    return;
                }

                log.log(Level.WARNING, "accepting a connection failed", LoggedThrowable.of(e));
                pause();
                continue;
            }

            if (closing.get()) {
                permits.release();
                closeQuietly(socket);
                return;
            }

            Connection connection = null;

            try {
                connection = new Connection(this, socket);
                connections.add(connection);
                connection.start(
                        "http-"
                                + serverSocket.getLocalPort()
                                + "-"
                                + connectionIds.incrementAndGet());
            } catch (Error | RuntimeException e) {
                if (connection != null) {
                    connections.remove(connection);
                }

                permits.release();
                closeQuietly(socket);
                log.log(Level.ERROR, "starting a connection failed", LoggedThrowable.of(e));
                pause();
            }
        }
    }

    private static void pause() {
        try {
            Thread.sleep(10L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    void connectionEnded(Connection connection) {
        if (connections.remove(connection)) {
            permits.release();
        }
    }

    private void guardWrites() {
        HttpTimeouts timeouts = options.timeouts();
        long writeTimeoutNanos = timeouts.writeTimeout().toNanos();
        long intervalMillis = Math.clamp(writeTimeoutNanos / 4L / 1000000L, 5, 1000);

        while (!guardStopped) {
            try {
                Thread.sleep(intervalMillis);
            } catch (InterruptedException e) {
                continue;
            }

            long now = System.nanoTime();

            for (Connection connection : connections) {
                connection.checkWrite(now, writeTimeoutNanos);
            }
        }
    }

    @Override
    public void close() {
        if (!closing.compareAndSet(false, true)) {
            if (!onConnectionThread()) {
                awaitUninterruptibly(closed);
            }
        } else {
            try {
                shutdown();
            } finally {
                closed.countDown();
            }
        }
    }

    private boolean onConnectionThread() {
        Thread current = Thread.currentThread();
        return connections.stream().anyMatch(connection -> connection.thread() == current);
    }

    private void shutdown() {
        long deadline = System.nanoTime() + options.timeouts().shutdownTimeout().toNanos();
        shutdownDeadline = deadline | 1L;
        boolean interrupted = false;
        closeQuietly(serverSocket);
        acceptor.interrupt();
        interrupted |= joinUninterruptibly(acceptor);
        Thread current = Thread.currentThread();
        var others =
                this.connections.stream()
                        .filter(connection -> connection.thread() != current)
                        .toList();

        for (Connection connection : others) {
            connection.closeIfIdle();
        }

        for (Connection connection : others) {
            interrupted |= joinUntil(connection.thread(), deadline);
        }

        var remaining =
                others.stream().filter(connection -> connection.thread().isAlive()).toList();
        if (!remaining.isEmpty()) {
            long inProgress =
                    remaining.stream().filter(connection -> !connection.lingering()).count();
            if (inProgress > 0L) {
                log.log(
                        Level.WARNING,
                        "shutdown timeout: aborting "
                                + inProgress
                                + " connection(s) still in progress");
            }

            remaining.forEach(Connection::abort);
            long abortDeadline = System.nanoTime() + ABORT_GRACE_NANOS;

            for (Connection connection : remaining) {
                interrupted |= joinUntil(connection.thread(), abortDeadline);
            }

            long stuck =
                    remaining.stream().filter(connection -> connection.thread().isAlive()).count();
            if (stuck > 0L) {
                log.log(
                        Level.WARNING,
                        "shutdown: "
                                + stuck
                                + " aborted connection thread(s) did not end; not waiting");
            }
        }

        guardStopped = true;
        guard.interrupt();
        interrupted |= joinUninterruptibly(guard);
        if (log.isLoggable(Level.INFO)) {
            log.log(Level.INFO, "stopped listening on port " + serverSocket.getLocalPort());
        }

        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void keepJvmAlive() {
        awaitUninterruptibly(closed);
        long deadline = this.shutdownDeadline;
        long earliest = System.nanoTime() + ABORT_GRACE_NANOS;
        if (deadline - earliest < 0L) {
            deadline = earliest;
        }

        var open = this.connections.stream().filter(connection -> !connection.aborted()).toList();

        for (Connection connection : open) {
            joinUntil(connection.thread(), deadline);
        }

        var remaining = open.stream().filter(connection -> connection.thread().isAlive()).toList();
        if (!remaining.isEmpty()) {
            long inProgress =
                    remaining.stream().filter(connection -> !connection.lingering()).count();
            if (inProgress > 0L) {
                log.log(
                        Level.WARNING,
                        "shutdown timeout: aborting "
                                + inProgress
                                + " connection(s) that called close()");
            }

            remaining.forEach(Connection::abort);
            long abortDeadline = System.nanoTime() + ABORT_GRACE_NANOS;

            for (Connection connection : remaining) {
                joinUntil(connection.thread(), abortDeadline);
            }
        }
    }

    private static boolean joinUntil(Thread thread, long deadline) {
        boolean interrupted = false;

        while (true) {
            long remainingNanos = deadline - System.nanoTime();
            if (remainingNanos <= 0L) {
                return interrupted;
            }

            try {
                thread.join(Duration.ofNanos(remainingNanos));
                return interrupted;
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
    }

    private static void awaitUninterruptibly(CountDownLatch latch) {
        boolean interrupted = false;

        while (true) {
            try {
                latch.await();
                break;
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }

        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean joinUninterruptibly(Thread thread) {
        boolean interrupted = false;

        while (true) {
            try {
                thread.join();
                return interrupted;
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
    }

    static void closeQuietly(AutoCloseable resource) {
        try {
            resource.close();
        } catch (Exception e) {
        }
    }
}
