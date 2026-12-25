package se.olaslab.psykologen.platform.http;

import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.atomic.AtomicReference;

/** En anslutning på sin egen virtuella tråd. Hanterar ett anrop i taget tills den stängs. */
final class Connection implements Runnable {
    static final long LINGER_NANOS = 2_000_000_000L;
    static final int LINGER_BYTES = 1048576;
    private final HttpServer server;
    private final Socket socket;
    private final InetSocketAddress remote;
    private final String peer;
    private final AtomicReference<State> state = new AtomicReference<>(State.IDLE);
    private volatile Thread thread;
    private volatile boolean aborted;
    private volatile boolean writeTimedOut;
    private volatile GuardedOutput guarded;
    private volatile ConnectionInput in;
    private BufferedOutputStream wire;
    private ResponseWriter writer;
    private boolean linger;

    Connection(HttpServer server, Socket socket) {
        this.server = server;
        this.socket = socket;
        remote = remoteAddress(socket);
        peer = String.valueOf(remote);
    }

    private static InetSocketAddress remoteAddress(Socket socket) {
        InetAddress inetAddress = socket.getInetAddress();
        if (inetAddress == null) {
            throw new IllegalStateException("the accepted socket has no remote address");
        }

        return new InetSocketAddress(inetAddress, socket.getPort());
    }

    void start(String name) {
        thread = Thread.ofVirtual().name(name).unstarted(this);
        thread.start();
    }

    Thread thread() {
        return thread;
    }

    boolean aborted() {
        return aborted;
    }

    boolean lingering() {
        return state.get() == State.LINGERING;
    }

    @Override
    public void run() {
        try {
            socket.setTcpNoDelay(true);
            in = new ConnectionInput(socket);
            guarded = new GuardedOutput(socket.getOutputStream());
            wire = new BufferedOutputStream(guarded, 8192);
            writer = new ResponseWriter(wire);
            serve();
        } catch (IOException e) {
            debug("connection from " + peer + " ended: " + LoggedThrowable.describe(e));
        } catch (Error | Exception e) {
            server.log().log(
                    Level.ERROR, "connection from " + peer + " failed", LoggedThrowable.of(e));
        } finally {
            try {
                closeSocket();
            } finally {
                server.connectionEnded(this);
            }
        }
    }

    private void serve() throws IOException {
        HttpLimits limits = server.options().limits();
        HttpTimeouts timeouts = server.options().timeouts();
        boolean first = true;

        while (true) {
            if (in.buffered() == 0) {
                if (!becomeIdle()) {
                    return;
                }

                in.timeoutPerRead(
                        HttpTimeouts.millis(
                                first ? timeouts.headerTimeout() : timeouts.idleTimeout()));

                try {
                    if (!in.await()) {
                        return;
                    }
                } catch (IOException e) {
                    return;
                }
            }

            if (!state.compareAndSet(State.IDLE, State.ACTIVE) && state.get() != State.ACTIVE) {
                return;
            }

            in.deadline(System.nanoTime() + timeouts.headerTimeout().toNanos());

            RequestParser.Head head;
            try {
                head = RequestParser.parse(in, limits);
            } catch (ProtocolException e) {
                debug(
                        "rejected a request from "
                                + peer
                                + ": "
                                + e.status()
                                + " ("
                                + e.getMessage()
                                + ")");
                sendError(e.status());
                return;
            } catch (SocketTimeoutException e) {
                debug("header timeout on the connection from " + peer);
                sendError(408);
                return;
            } catch (EOFException e) {
                return;
            }

            if (!exchange(head)) {
                return;
            }

            first = false;
        }
    }

    private boolean becomeIdle() {
        return !state.compareAndSet(State.ACTIVE, State.IDLE) && state.get() != State.IDLE
                ? false
                : !server.closing();
    }

    private boolean exchange(RequestParser.Head head) throws IOException {
        HttpServerOptions options = server.options();
        writer.reset();
        BodyStream body =
                new BodyStream(
                        in,
                        head,
                        options.limits(),
                        HttpTimeouts.millis(options.timeouts().readTimeout()),
                        () -> {
                            if (head.expectContinue() && !writer.committed()) {
                                writer.sendContinue();
                            }
                        });
        Request request = new Request(head, body, remote);
        boolean headOnly = head.method().equals("HEAD");
        Outcome outcome = skipUnreadBodyOrFail(handle(request, body), request, head, body);
        boolean close = shouldClose(head, body, outcome.failed());

        writer.send(outcome.response(), headOnly, close);
        body.end();
        if (close) {
            linger = true;
            return false;
        }

        return body.skipRest();
    }

    private Outcome skipUnreadBodyOrFail(
            Outcome outcome, Request request, RequestParser.Head head, BodyStream body) {
        boolean mustSkip =
                !outcome.failed() && body.failure() == null && !awaitsContinue(head, body);
        return mustSkip && !body.skipRest()
                ? new Outcome(bodyFailureResponse(request, body), true)
                : outcome;
    }

    private Outcome handle(Request request, BodyStream body) {
        Throwable failure;
        try {
            Response response = server.handler().handle(request);
            if (response != null) {
                return new Outcome(response, false);
            }

            failure = new NullPointerException("the handler returned null");
        } catch (Error | Exception e) {
            failure = e;
        }

        if (body.failure() != null) {
            return new Outcome(bodyFailureResponse(request, body), true);
        }

        logFailure(request, "the handler failed", failure);
        return new Outcome(errorResponse(500), true);
    }

    private static boolean awaitsContinue(RequestParser.Head head, BodyStream body) {
        return head.expectContinue() && !body.started() && !body.finished();
    }

    private boolean shouldClose(RequestParser.Head head, BodyStream body, boolean failed) {
        return failed
                || head.closeRequested()
                || head.version() == HttpVersion.HTTP_1_0
                || body.failure() != null
                || awaitsContinue(head, body)
                || server.closing();
    }

    private Response bodyFailureResponse(Request request, BodyStream body) {
        debug(
                "request body failed on "
                        + request
                        + " from "
                        + peer
                        + ": "
                        + body.failure().status()
                        + " ("
                        + body.failure().getMessage()
                        + ")");
        return errorResponse(body.failure().status());
    }

    private void logFailure(Request request, String what, Throwable e) {
        if (!(e instanceof IOException) || !writeTimedOut && !aborted) {
            server.log().log(
                    Level.ERROR, what + " on " + request + " from " + peer, LoggedThrowable.of(e));
        } else {
            debug(what + " on " + request + " from " + peer + ": " + LoggedThrowable.describe(e));
        }
    }

    private void sendError(int status) {
        writer.reset();
        linger = true;

        try {
            writer.send(errorResponse(status), false, true);
        } catch (IOException e) {
            linger = false;
        }
    }

    static Response errorResponse(int status) {
        return Response.text(status, ResponseWriter.reason(status) + "\n");
    }

    private void debug(String message) {
        Logger log = server.log();
        if (log.isLoggable(Level.DEBUG)) {
            log.log(Level.DEBUG, message);
        }
    }

    void closeIfIdle() {
        if (state.compareAndSet(State.IDLE, State.CLOSED)) {
            HttpServer.closeQuietly(socket);
        }
    }

    void abort() {
        aborted = true;
        state.set(State.CLOSED);
        HttpServer.closeQuietly(socket);
        Thread thread = this.thread;
        if (thread != null && thread != Thread.currentThread()) {
            thread.interrupt();
        }
    }

    void checkWrite(long now, long limitNanos) {
        GuardedOutput guarded = this.guarded;
        if (guarded != null && guarded.stalled(now, limitNanos)) {
            writeTimedOut = true;
            aborted = true;
            HttpServer.closeQuietly(socket);
        }
    }

    private void closeSocket() {
        if (linger && !aborted) {
            lingerBeforeClose();
        }

        state.set(State.CLOSED);
        HttpServer.closeQuietly(socket);
    }

    private void lingerBeforeClose() {
        try {
            wire.flush();
            socket.shutdownOutput();

            if (enterLingering()) {
                drainInput(lingerDeadline());
            }
        } catch (IOException e) {
        }
    }

    private boolean enterLingering() {
        State state = this.state.get();
        return (state == State.ACTIVE || state == State.IDLE)
                && this.state.compareAndSet(state, State.LINGERING);
    }

    private long lingerDeadline() {
        long deadline = System.nanoTime() + LINGER_NANOS;
        long shutdownDeadline = server.shutdownDeadline();
        return shutdownDeadline != 0L && shutdownDeadline - deadline < 0L
                ? shutdownDeadline
                : deadline;
    }

    private void drainInput(long deadline) throws IOException {
        long drained = 0L;
        byte[] bytes = new byte[8192];

        while (drained < LINGER_BYTES) {
            long timeoutMillis = (deadline - System.nanoTime()) / 1000000L;
            if (timeoutMillis <= 0L) {
                return;
            }

            in.timeoutPerRead((int) timeoutMillis);
            int count = in.read(bytes, 0, bytes.length);
            if (count < 0) {
                return;
            }

            drained += count;
        }
    }

    private record Outcome(Response response, boolean failed) {}

    static enum State {
        IDLE,
        ACTIVE,
        LINGERING,
        CLOSED;
    }
}
