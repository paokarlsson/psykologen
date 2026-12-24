package se.olaslab.psykologen.platform.json.codec;

import java.util.List;

/** Begränsar nästlingen under en skrivning. */
final class Encoding {
    private int depth;

    static JsonMappingException fail(Path path, String message) {
        return new JsonMappingException(List.of(new JsonProblem(path.toString(), message)));
    }

    static JsonMappingException nullValue(Path path) {
        return fail(path, "value is null (wrap the codec in nullable(...) to write null)");
    }

    void enter(Path path) {
        if (depth >= Decoding.MAX_DEPTH) {
            throw fail(
                    path,
                    "nesting deeper than " + Decoding.MAX_DEPTH + " levels of objects and arrays");
        }

        depth++;
    }

    void exit() {
        depth--;
    }
}
