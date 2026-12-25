package se.olaslab.psykologen.platform.json.codec;

import java.util.Objects;

/** Ett fel, och vägen till värdet det gäller. */
public record JsonProblem(String path, String message) {
    public JsonProblem(String path, String message) {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(message, "message");
        this.path = path;
        this.message = message;
    }

    @Override
    public String toString() {
        return path + ": " + message;
    }
}
