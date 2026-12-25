package se.olaslab.psykologen.platform.security.web;

import se.olaslab.psykologen.platform.security.Identity;

import java.util.Objects;
import java.util.Optional;

/** Vem anropet kommer från, om någon är inloggad. */
public record SecurityContext(Optional<Identity> identity) {
    public SecurityContext(Optional<Identity> identity) {
        Objects.requireNonNull(identity, "identity");
        this.identity = identity;
    }
}
