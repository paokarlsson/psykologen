package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Response;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Sessioner i minnet. Cookiens id sparas bara hashat. */
public final class Sessions {
    private static final AttributeKey<SessionState> STATE =
            AttributeKey.of("web.sessions", SessionState.class);
    private static final String MISSING_FILTER =
            "the request has no session state: register sessions.filter() on the router, before the"
                    + " filters and handlers that use sessions";
    static final Duration SWEEP_INTERVAL = Duration.ofMinutes(1L);
    static final int ID_BYTES = 32;
    static final int ID_LENGTH = 43;
    private static final String PLACEHOLDER = "A".repeat(ID_LENGTH);
    private final SessionOptions options;
    private final InstantSource clock;
    private final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<Key, SessionEntry> store = new ConcurrentHashMap<>();
    private final AtomicInteger count = new AtomicInteger();
    private final AtomicReference<Instant> nextSweep;
    private final AtomicReference<Instant> nothingExpiresBefore =
            new AtomicReference<>(Instant.MIN);
    private final AtomicInteger sweeps = new AtomicInteger();
    final AtomicBoolean sweeping = new AtomicBoolean();
    private final AtomicLong uses = new AtomicLong();
    private final ConcurrentHashMap<String, UserSessions> users = new ConcurrentHashMap<>();
    private final ResponseCookie template;
    private final ResponseCookie removal;
    private final ResponseCookie secureRemoval;
    private final Filter filter;

    private Sessions(SessionOptions options, InstantSource clock) {
        this.options = options;
        this.clock = clock;
        template = template(options);
        removal =
                attributes(ResponseCookie.of(options.cookieName(), ""), template)
                        .maxAge(Duration.ZERO)
                        .build();
        secureRemoval =
                attributes(ResponseCookie.of(options.cookieName(), ""), template)
                        .secure(true)
                        .maxAge(Duration.ZERO)
                        .build();
        nextSweep = new AtomicReference<>(clock.instant().plus(SWEEP_INTERVAL));
        filter = this::apply;
    }

    public static Sessions inMemory(SessionOptions options, InstantSource clock) {
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(clock, "clock");
        return new Sessions(options, clock);
    }

    public Filter filter() {
        return filter;
    }

    public static Optional<Session> find(WebRequest request) {
        return state(request).find();
    }

    public static Session renewFor(WebRequest request, String user, int heldLimit) {
        SessionState sessionState = state(request);
        Objects.requireNonNull(user, "user");
        if (user.isEmpty()) {
            throw new IllegalArgumentException("user must not be empty");
        }

        if (heldLimit < 1) {
            throw new IllegalArgumentException("maxPerUser must be at least 1, was " + heldLimit);
        }

        return sessionState.renewFor(user, heldLimit);
    }

    public static void invalidate(WebRequest request) {
        state(request).invalidate();
    }

    @Override
    public String toString() {
        return "Sessions["
                + count.get()
                + " sessions, max "
                + options.maxSessions()
                + ", idle "
                + options.idleTimeout()
                + ", cookie "
                + options.cookieName()
                + "]";
    }

    private static SessionState state(WebRequest request) {
        Objects.requireNonNull(request, "request");
        return request.attribute(STATE)
                .orElseThrow(() -> new IllegalStateException(MISSING_FILTER));
    }

    private Response apply(WebRequest request, Filter.Chain chain) throws Exception {
        if (request.attribute(STATE).isPresent()) {
            throw new IllegalStateException(
                    "the session filter ran twice for one request: register one Sessions.filter(),"
                            + " once, on the router");
        }

        Instant now = clock.instant();
        sweepIfDue(now);
        SessionState state =
                new SessionState(
                        this,
                        lookup(request.cookieAll(options.cookieName()), now),
                        isHttps(request));

        Response response;
        try {
            response = chain.proceed(request.withAttribute(STATE, state));
        } catch (Throwable e) {
            state.abandon();
            throw e;
        }

        return state.finish(response);
    }

    private Session lookup(List<String> ids, Instant now) {
        for (String id : ids) {
            if (isWellFormed(id)) {
                Key key = keyOf(id);
                SessionEntry entry = store.get(key);
                if (entry != null) {
                    Session session = entry.use(key, now);
                    if (session != null) {
                        return session;
                    }
                }
            }
        }

        return null;
    }

    static boolean isWellFormed(String id) {
        if (id.length() != ID_LENGTH) {
            return false;
        }

        for (int i = 0; i < ID_LENGTH; i++) {
            char c = id.charAt(i);
            boolean allowed =
                    c >= 'A' && c <= 'Z'
                            || c >= 'a' && c <= 'z'
                            || c >= '0' && c <= '9'
                            || c == '-'
                            || c == '_';
            if (!allowed) {
                return false;
            }
        }

        return true;
    }

    private void sweepIfDue(Instant now) {
        Instant due = nextSweep.get();
        boolean clockMovedBack = now.isBefore(due.minus(SWEEP_INTERVAL));
        if ((!now.isBefore(due) || clockMovedBack)
                && nextSweep.compareAndSet(due, now.plus(SWEEP_INTERVAL))) {
            trySweep(now);
        }
    }

    private boolean trySweep(Instant now) {
        if (!sweeping.compareAndSet(false, true)) {
            return false;
        }

        try {
            sweep(now);
        } finally {
            sweeping.set(false);
        }

        return true;
    }

    private void sweep(Instant now) {
        sweeps.incrementAndGet();
        Instant earliest = now.plus(options.idleTimeout());

        for (SessionEntry entry : store.values()) {
            Instant expires = entry.expireIfDue(now);
            if (expires != null && expires.isBefore(earliest)) {
                earliest = expires;
            }
        }

        nothingExpiresBefore.set(earliest);
    }

    Issued create() {
        Instant now = clock.instant();
        if (!reserve()) {
            if (!now.isBefore(nothingExpiresBefore.get()) && !trySweep(now)) {
                throw unavailable();
            }

            if (!reserve()) {
                throw unavailable();
            }
        }

        try {
            String id;
            Key key;
            SessionEntry entry;
            do {
                id = newId();
                key = keyOf(id);
                entry = new SessionEntry(this, key, now);
            } while (store.putIfAbsent(key, entry) != null);

            return new Issued(entry.firstView(), id);
        } catch (Error | RuntimeException e) {
            count.decrementAndGet();
            throw e;
        }
    }

    private static WebException unavailable() {
        return new WebException(503, "The server cannot take more sessions right now.");
    }

    private boolean reserve() {
        int current;
        do {
            current = count.get();
            if (current >= options.maxSessions()) {
                return false;
            }
        } while (!count.compareAndSet(current, current + 1));

        return true;
    }

    boolean claim(Key key, SessionEntry entry) {
        return store.putIfAbsent(key, entry) == null;
    }

    void unlink(Key key, SessionEntry entry) {
        store.remove(key, entry);
    }

    void release(Key key, SessionEntry entry) {
        if (store.remove(key, entry)) {
            count.decrementAndGet();
        }
    }

    void join(String user, SessionEntry entry) {
        users.compute(
                user,
                (name, existing) -> {
                    UserSessions sessions = existing == null ? new UserSessions() : existing;
                    sessions.entries.add(entry);
                    return sessions;
                });
    }

    void leave(String user, SessionEntry entry) {
        users.computeIfPresent(
                user,
                (name, sessions) -> {
                    sessions.entries.remove(entry);
                    return (sessions.entries.isEmpty() ? null : sessions);
                });
    }

    void limit(String user, int max, SessionEntry current) {
        UserSessions sessions = users.get(user);
        if (sessions != null) {
            synchronized (sessions) {
                while (true) {
                    SessionEntry oldest = null;
                    long oldestUse = Long.MAX_VALUE;
                    int active = 0;

                    for (SessionEntry entry : sessions.entries) {
                        long useOrder = entry.useOrderAs(user);
                        if (useOrder >= 0L) {
                            active++;
                            if (entry != current && useOrder < oldestUse && !entry.held()) {
                                oldest = entry;
                                oldestUse = useOrder;
                            }
                        }
                    }

                    if (active <= max || oldest == null) {
                        return;
                    }

                    oldest.endIfUnusedSince(user, oldestUse);
                }
            }
        }
    }

    long nextUse() {
        return uses.incrementAndGet();
    }

    String newId() {
        byte[] bytes = new byte[ID_BYTES];
        random.nextBytes(bytes);
        String id = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Arrays.fill(bytes, (byte) 0);
        return id;
    }

    static Key keyOf(String id) {
        MessageDigest sha256;
        try {
            sha256 = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }

        byte[] bytes = id.getBytes(StandardCharsets.US_ASCII);
        byte[] hash = sha256.digest(bytes);
        ByteBuffer words = ByteBuffer.wrap(hash);
        Key result = new Key(words.getLong(), words.getLong(), words.getLong(), words.getLong());
        Arrays.fill(bytes, (byte) 0);
        Arrays.fill(hash, (byte) 0);
        return result;
    }

    Instant now() {
        return clock.instant();
    }

    Duration idleTimeout() {
        return options.idleTimeout();
    }

    private static boolean isHttps(WebRequest request) {
        return request.scheme().equals("https");
    }

    ResponseCookie sessionCookie(String value, boolean https) {
        return attributes(ResponseCookie.of(options.cookieName(), value), template)
                .secure(template.secure() || https)
                .build();
    }

    ResponseCookie removalCookie(boolean https) {
        return https ? secureRemoval : removal;
    }

    private static ResponseCookie template(SessionOptions options) {
        ResponseCookie.Builder builder =
                options.cookie().apply(ResponseCookie.of(options.cookieName(), PLACEHOLDER));
        if (builder == null) {
            throw new IllegalArgumentException(
                    "the session cookie function of SessionOptions returned null");
        }

        ResponseCookie result;
        try {
            result = builder.build();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "the session cookie function of SessionOptions gives an invalid cookie: "
                            + e.getMessage(),
                    e);
        }

        if (!result.name().equals(options.cookieName()) || !result.value().equals(PLACEHOLDER)) {
            throw new IllegalArgumentException(
                    "the session cookie function of SessionOptions must return the builder it gets,"
                            + " with attributes changed (it returned one for the cookie "
                            + Text.quote(result.name())
                            + ")");
        }

        if (!result.maxAge().filter(Duration::isZero).isPresent()) {
            return result;
        }

        throw new IllegalArgumentException(
                "the session cookie function of SessionOptions sets Max-Age=0, which removes the"
                        + " cookie at once; leave maxAge out for a session cookie");
    }

    private static ResponseCookie.Builder attributes(
            ResponseCookie.Builder builder, ResponseCookie source) {
        ResponseCookie.Builder result =
                builder.path(source.path())
                        .secure(source.secure())
                        .httpOnly(source.httpOnly())
                        .sameSite(source.sameSite());
        if (source.domain().isPresent()) {
            result = result.domain(source.domain().get());
        }

        if (source.maxAge().isPresent()) {
            result = result.maxAge(source.maxAge().get());
        }

        return result;
    }

    record Issued(Session session, String id) {
        @Override
        public String toString() {
            return "Issued";
        }
    }

    record Key(long a, long b, long c, long d) {
        @Override
        public String toString() {
            return "Key";
        }
    }

    private static final class UserSessions {
        final Set<SessionEntry> entries = ConcurrentHashMap.newKeySet();
    }
}
