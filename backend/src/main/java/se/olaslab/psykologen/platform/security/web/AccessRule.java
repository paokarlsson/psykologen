package se.olaslab.psykologen.platform.security.web;

import se.olaslab.psykologen.platform.security.Identity;

import java.util.Optional;

/** Vem som får göra en begäran. */
@FunctionalInterface
public interface AccessRule {
    boolean allows(Optional<Identity> identity);

    static AccessRule permitAll() {
        return identity -> true;
    }

    static AccessRule authenticated() {
        return Optional::isPresent;
    }
}
