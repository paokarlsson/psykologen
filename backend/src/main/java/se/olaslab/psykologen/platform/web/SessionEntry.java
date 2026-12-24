package se.olaslab.psykologen.platform.web;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Det lagrade tillståndet bakom en {@link Session}. */
final class SessionEntry {
    private final Sessions owner;
    private final Map<AttributeKey<?>, Object> attributes = new HashMap<>();
    private Sessions.Key key;
    private long generation;
    private Instant lastUsed;
    private long useOrder;
    private String user;
    private int logins;
    private boolean ended;

    SessionEntry(Sessions owner, Sessions.Key key, Instant lastUsed) {
        this.owner = owner;
        this.key = key;
        this.lastUsed = lastUsed;
        useOrder = owner.nextUse();
    }

    synchronized Session firstView() {
        return new Session(this, generation);
    }

    synchronized Session use(Sessions.Key o, Instant lastUsed) {
        if (alive(lastUsed) && key.equals(o)) {
            touch(lastUsed);
            return new Session(this, generation);
        }

        return null;
    }

    synchronized boolean visible(Session session) {
        return alive(owner.now()) && session.generation == generation;
    }

    synchronized Optional<Object> get(Session session, AttributeKey<?> attributeKey) {
        return visible(session)
                ? Optional.ofNullable(attributes.get(attributeKey))
                : Optional.empty();
    }

    synchronized void put(Session session, AttributeKey<?> attributeKey, Object value) {
        if (!visible(session)) {
            throw new IllegalStateException(
                    "the session has been invalidated, has expired or has a new id that this"
                            + " request does not know");
        }

        attributes.put(attributeKey, value);
    }

    synchronized String renew(Session session) {
        if (!visible(session)) {
            return null;
        }

        Instant now = owner.now();

        String id;
        Sessions.Key key;
        do {
            id = owner.newId();
            key = Sessions.keyOf(id);
        } while (!owner.claim(key, this));

        owner.unlink(this.key, this);
        this.key = key;
        generation++;
        session.generation = generation;
        touch(now);
        return id;
    }

    synchronized boolean invalidate(Session session) {
        if (!visible(session)) {
            return false;
        }

        end();
        return true;
    }

    synchronized Instant expireIfDue(Instant instant) {
        return alive(instant) ? lastUsed.plus(owner.idleTimeout()) : null;
    }

    synchronized String user(Session session) {
        return visible(session) ? user : null;
    }

    synchronized String renewFor(Session session, String user) {
        String renew = renew(session);
        if (renew != null) {
            hold(session, user);
        }

        return renew;
    }

    synchronized boolean hold(Session session, String user) {
        if (!visible(session)) {
            return false;
        }

        if (!user.equals(this.user)) {
            if (this.user != null) {
                owner.leave(this.user, this);
            }

            owner.join(user, this);
            this.user = user;
        }

        logins++;
        return true;
    }

    synchronized void release() {
        logins--;
    }

    synchronized boolean held() {
        return logins > 0;
    }

    synchronized long useOrderAs(String name) {
        return alive(owner.now()) && name.equals(user) ? useOrder : -1L;
    }

    synchronized void endIfUnusedSince(String name, long useOrder) {
        if (alive(owner.now()) && name.equals(user) && this.useOrder == useOrder && logins == 0) {
            end();
        }
    }

    synchronized int size() {
        return attributes.size();
    }

    private boolean alive(Instant instant) {
        if (ended) {
            return false;
        }

        if (!instant.isBefore(lastUsed.plus(owner.idleTimeout()))) {
            end();
            return false;
        }

        return true;
    }

    private void touch(Instant lastUsed) {
        if (lastUsed.isAfter(this.lastUsed)) {
            this.lastUsed = lastUsed;
        }

        useOrder = owner.nextUse();
    }

    private void end() {
        ended = true;
        owner.release(key, this);
        if (user != null) {
            owner.leave(user, this);
            user = null;
        }

        attributes.clear();
    }

    @Override
    public String toString() {
        return "SessionEntry";
    }
}
