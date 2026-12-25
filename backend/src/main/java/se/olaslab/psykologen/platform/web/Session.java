package se.olaslab.psykologen.platform.web;

import java.util.Objects;
import java.util.Optional;

/** En inloggad webbläsares session. */
public final class Session {
    private final SessionEntry entry;
    long generation;

    Session(SessionEntry entry, long generation) {
        this.entry = entry;
        this.generation = generation;
    }

    public <T> Optional<T> get(AttributeKey<T> key) {
        Objects.requireNonNull(key, "key");
        return entry.get(this, key).map(key.type()::cast);
    }

    public <T> void put(AttributeKey<T> key, T value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        if (!key.type().isInstance(value)) {
            throw new ClassCastException(
                    "a value of type "
                            + value.getClass().getName()
                            + " cannot be put under "
                            + key);
        }

        entry.put(this, key, value);
    }

    boolean visible() {
        return entry.visible(this);
    }

    boolean invalidate() {
        return entry.invalidate(this);
    }

    SessionEntry entry() {
        return entry;
    }

    String user() {
        return entry.user(this);
    }

    @Override
    public String toString() {
        if (!visible()) {
            return "Session[ended]";
        }

        int length = entry.size();
        return "Session[" + length + (length == 1 ? " attribute]" : " attributes]");
    }
}
