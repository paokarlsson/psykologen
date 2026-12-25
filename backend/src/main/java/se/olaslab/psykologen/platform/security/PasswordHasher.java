package se.olaslab.psykologen.platform.security;

import java.util.Map;

/** Hashar lösenord och jämför dem med sparade hashar. */
public interface PasswordHasher {
    String hash(CharSequence password);

    boolean matches(CharSequence password, String encoded);

    static PasswordHasher delegating(
            String defaultId, Map<String, ? extends PasswordHasher> hashers) {
        return DelegatingPasswordHasher.of(defaultId, hashers);
    }
}
