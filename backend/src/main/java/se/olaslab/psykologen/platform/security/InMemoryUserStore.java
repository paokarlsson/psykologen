package se.olaslab.psykologen.platform.security;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Användare som hålls i minnet. */
public final class InMemoryUserStore implements UserStore {
    private final ConcurrentMap<String, User> users = new ConcurrentHashMap<>();

    public void add(User user) {
        Objects.requireNonNull(user, "user");
        if (users.putIfAbsent(user.username(), user) != null) {
            throw new IllegalArgumentException("a user with this username already exists");
        }
    }

    @Override
    public Optional<User> find(String username) {
        Objects.requireNonNull(username, "username");
        return Optional.ofNullable(users.get(username));
    }

    @Override
    public String toString() {
        return "InMemoryUserStore[users=" + users.size() + "]";
    }
}
