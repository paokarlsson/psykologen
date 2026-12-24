package se.olaslab.psykologen.platform.security;

import java.util.Objects;
import java.util.Set;

/** En användare med sin lösenordshash. */
public record User(String username, String passwordHash, Set<String> roles, boolean enabled) {
    public User(String username, String passwordHash, Set<String> roles, boolean enabled) {
        Names.username(username, "username");
        Objects.requireNonNull(passwordHash, "passwordHash");
        roles = Names.roles(roles);
        this.username = username;
        this.passwordHash = passwordHash;
        this.roles = roles;
        this.enabled = enabled;
    }

    @Override
    public String toString() {
        return "User[username="
                + Names.escape(username)
                + ", roles="
                + roles
                + ", enabled="
                + enabled
                + "]";
    }
}
