package se.olaslab.psykologen.platform.security;

import java.util.Optional;

/** Slår upp användare på namn. */
@FunctionalInterface
public interface UserStore {
    Optional<User> find(String username);
}
