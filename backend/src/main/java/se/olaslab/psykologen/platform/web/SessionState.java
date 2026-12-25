package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Response;

import java.util.Optional;

/** Sessionen under ett anrop, och den cookie svaret ska sätta. */
final class SessionState {
    private final Sessions owner;
    private final boolean https;
    private Session session;
    private String issued;
    private boolean cleared;
    private boolean finished;
    private SessionEntry held;
    private String heldUser;
    private int heldLimit;

    SessionState(Sessions owner, Session session, boolean https) {
        this.owner = owner;
        this.session = session;
        this.https = https;
    }

    synchronized Optional<Session> find() {
        return Optional.ofNullable(current());
    }

    synchronized Session renewFor(String user, int heldLimit) {
        requireOpen("renewFor");
        Session current = current();
        String previousUser = current == null ? null : current.user();
        if (previousUser != null && !previousUser.equals(user)) {
            invalidate();
        } else if (current != null) {
            String issued = current.entry().renewFor(current, user);
            if (issued != null) {
                this.issued = issued;
                cleared = false;
                return recordHold(current, user, heldLimit);
            }

            this.session = null;
        }

        owner.limit(user, heldLimit - 1, null);
        Session session = create("renewFor");
        return session.entry().hold(session, user) ? recordHold(session, user, heldLimit) : session;
    }

    private Session recordHold(Session session, String heldUser, int heldLimit) {
        SessionEntry held = this.held;
        this.held = session.entry();
        this.heldUser = heldUser;
        this.heldLimit = heldLimit;
        if (held != null) {
            held.release();
        }

        return session;
    }

    synchronized void invalidate() {
        Session current = current();
        if (current != null) {
            current.invalidate();
            session = null;
            issued = null;
            cleared = !finished;
        }
    }

    synchronized Response finish(Response response) {
        finished = true;
        release();
        ResponseCookie cookie = null;
        if (issued != null) {
            cookie = owner.sessionCookie(issued, https);
            issued = null;
        } else if (cleared) {
            cookie = owner.removalCookie(https);
            cleared = false;
        }

        return cookie == null
                ? response
                : CacheControl.withoutSharedCache(Responses.withCookie(response, cookie));
    }

    private void release() {
        SessionEntry held = this.held;
        if (held != null) {
            this.held = null;
            held.release();
            owner.limit(heldUser, heldLimit, held);
        }
    }

    synchronized void abandon() {
        finished = true;
        if (issued != null && session != null) {
            session.invalidate();
            session = null;
        }

        issued = null;
        cleared = false;
        release();
    }

    private Session current() {
        if (session != null && !session.visible()) {
            session = null;
        }

        return session;
    }

    private Session create(String what) {
        requireOpen(what);
        Sessions.Issued issued = owner.create();
        session = issued.session();
        this.issued = issued.id();
        cleared = false;
        return session;
    }

    private void requireOpen(String what) {
        if (finished) {
            throw new IllegalStateException(
                    "Sessions."
                            + what
                            + " was called after the response of the request was built; call it"
                            + " while the request is handled");
        }
    }

    @Override
    public String toString() {
        return "SessionState";
    }
}
