package se.olaslab.psykologen.platform.security;

import java.util.Set;

/** Den inloggade användaren. */
public record Identity(String name, Set<String> roles) {
    public Identity(String name, Set<String> roles) {
        Names.username(name, "name");
        roles = Names.roles(roles);
        this.name = name;
        this.roles = roles;
    }

    @Override
    public String toString() {
        return "Identity[name=" + Names.escape(name) + ", roles=" + roles + "]";
    }
}
