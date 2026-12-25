package se.olaslab.psykologen.platform.security;

import java.util.Objects;

/** Resultatet av ett inloggningsförsök. */
public sealed interface AuthResult {
    public record Authenticated(Identity identity) implements AuthResult {
        public Authenticated {
            Objects.requireNonNull(identity, "identity");
        }
    }

    public record Failed(Failure reason) implements AuthResult {
        public Failed {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
