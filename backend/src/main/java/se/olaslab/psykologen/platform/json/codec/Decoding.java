package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonLimits;

import java.util.ArrayList;
import java.util.List;

/** Samlar felen under en läsning och begränsar nästlingen. */
final class Decoding {
    static final int MAX_PROBLEMS = 100;
    static final int MAX_DEPTH = JsonLimits.DEFAULT.maxDepth();
    private final ArrayList<JsonProblem> problems = new ArrayList<>();
    private int count;
    private int depth;

    void report(Path path, String message) {
        count++;
        if (problems.size() < MAX_PROBLEMS) {
            problems.add(new JsonProblem(path.toString(), message));
        }
    }

    int count() {
        return count;
    }

    /** Falskt, och ett fel, när nästlingen är för djup. */
    boolean enter(Path path) {
        if (depth >= MAX_DEPTH) {
            report(path, "nesting deeper than " + MAX_DEPTH + " levels of objects and arrays");
            return false;
        }

        depth++;
        return true;
    }

    void exit() {
        depth--;
    }

    List<JsonProblem> problems() {
        if (count <= problems.size()) {
            return List.copyOf(problems);
        }

        List<JsonProblem> listed = new ArrayList<>(problems);
        int omitted = count - problems.size();
        listed.add(
                new JsonProblem(
                        Path.ROOT.toString(),
                        omitted
                                + " more problem"
                                + (omitted == 1 ? "" : "s")
                                + " not listed (at most 100 are listed)"));
        return List.copyOf(listed);
    }
}
