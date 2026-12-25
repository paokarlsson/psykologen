package se.olaslab.psykologen.platform.security.web;

import se.olaslab.psykologen.platform.web.WebRequest;

import java.util.Objects;

/** Avgör om en {@link AccessRule} gäller för en begäran. */
@FunctionalInterface
public interface RequestMatcher {
    /**
     * Matchar allt. En gemensam instans, så att {@link WebSecurity} känner igen regler som står
     * efter den.
     */
    RequestMatcher ANY = request -> true;

    boolean matches(WebRequest request);

    /** Matchar en enda väg, jämförd med begärans avkodade sökväg. */
    static RequestMatcher exactly(String path) {
        if (!Objects.requireNonNull(path, "path").startsWith("/")) {
            throw new IllegalArgumentException("the path must start with /, was " + path);
        }
        return request -> request.path().equals(path);
    }

    static RequestMatcher anyRequest() {
        return ANY;
    }
}
