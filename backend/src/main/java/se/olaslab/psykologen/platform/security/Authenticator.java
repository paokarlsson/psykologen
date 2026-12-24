package se.olaslab.psykologen.platform.security;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Objects;

/** Prövar användarnamn och lösenord. Ett okänt namn kostar lika mycket tid som ett fel lösenord. */
public final class Authenticator {
    private static final String DUMMY_PASSWORD = "no such user";
    private static final AuthResult BAD_CREDENTIALS =
            new AuthResult.Failed(Failure.BAD_CREDENTIALS);
    private static final AuthResult DISABLED = new AuthResult.Failed(Failure.DISABLED);
    private final UserStore store;
    private final PasswordHasher hasher;
    private final Logger log;
    private final String dummyHash;

    private Authenticator(UserStore store, PasswordHasher hasher, Logger log) {
        this.store = Objects.requireNonNull(store, "store");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        this.log = Objects.requireNonNull(log, "log");
        dummyHash =
                Objects.requireNonNull(hasher.hash(DUMMY_PASSWORD), "hasher.hash returned null");
    }

    public static Authenticator of(UserStore store, PasswordHasher hasher) {
        return new Authenticator(
                store, hasher, System.getLogger("se.olaslab.psykologen.platform.security"));
    }

    public AuthResult authenticate(String username, CharSequence password) {
        if (username != null
                && !username.isEmpty()
                && username.length() <= 256
                && password != null) {
            var user = Objects.requireNonNull(store.find(username), "UserStore.find returned null");
            if (user.isEmpty()) {
                hasher.matches(password, dummyHash);
                return BAD_CREDENTIALS;
            }

            User found = user.get();
            String passwordHash = found.passwordHash();

            boolean matches;
            try {
                matches = hasher.matches(password, passwordHash);
            } catch (IllegalArgumentException e) {
                hasher.matches(password, dummyHash);
                log.log(
                        Level.WARNING,
                        "login refused, the stored password hash is malformed: "
                                + Names.escape(e.getClass().getName()));
                return BAD_CREDENTIALS;
            }

            if (!matches) {
                return BAD_CREDENTIALS;
            }

            if (!found.enabled()) {
                return DISABLED;
            }

            return new AuthResult.Authenticated(new Identity(found.username(), found.roles()));
        }

        hasher.matches((password == null ? DUMMY_PASSWORD : password), dummyHash);
        return BAD_CREDENTIALS;
    }

    @Override
    public String toString() {
        return "Authenticator[hasher=" + hasher + "]";
    }
}
