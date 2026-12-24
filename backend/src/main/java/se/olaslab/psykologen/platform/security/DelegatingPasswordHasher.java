package se.olaslab.psykologen.platform.security;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Väljer hashare efter prefixet i den sparade hashen, som {@code {bcrypt}}. */
final class DelegatingPasswordHasher implements PasswordHasher {
    static final int MAX_ID_CHARS = 100;
    private final String defaultId;
    private final PasswordHasher defaultHasher;
    private final String prefix;
    private final Map<String, PasswordHasher> hashers;
    private final List<String> ids;

    private DelegatingPasswordHasher(String defaultId, Map<String, PasswordHasher> map) {
        this.defaultId = defaultId;
        defaultHasher = map.get(defaultId);
        prefix = "{" + defaultId + "}";
        hashers = Map.copyOf(map);
        ids = map.keySet().stream().sorted().toList();
    }

    static DelegatingPasswordHasher of(
            String defaultId, Map<String, ? extends PasswordHasher> hashers) {
        Objects.requireNonNull(defaultId, "defaultId");
        Objects.requireNonNull(hashers, "hashers");
        Map<String, PasswordHasher> map = new HashMap<>();

        for (var entry : hashers.entrySet()) {
            String id = Objects.requireNonNull(entry.getKey(), "an id in hashers is null");
            PasswordHasher hasher =
                    Objects.requireNonNull(
                            (PasswordHasher) entry.getValue(), "a hasher in hashers is null");
            map.put(id, hasher);
        }

        if (map.isEmpty()) {
            throw new IllegalArgumentException("hashers must not be empty");
        }

        for (String id : map.keySet()) {
            checkId(id);
        }

        if (!map.containsKey(defaultId)) {
            throw new IllegalArgumentException("defaultId must be one of the ids in hashers");
        }

        return new DelegatingPasswordHasher(defaultId, map);
    }

    private static void checkId(String id) {
        if (id.isEmpty() || id.length() > MAX_ID_CHARS) {
            throw new IllegalArgumentException("an id must be 1 to 100 characters");
        }

        int i = 0;

        while (i < id.length()) {
            char c = id.charAt(i);
            if (c >= '!' && c <= '~') {
                if (c != '{' && c != '}') {
                    i++;
                    continue;
                }

                throw new IllegalArgumentException("an id must not contain { or }");
            }

            throw new IllegalArgumentException(
                    "an id must be printable ASCII without spaces (0x21 to 0x7E)");
        }
    }

    @Override
    public String hash(CharSequence password) {
        Objects.requireNonNull(password, "password");
        String hash =
                Objects.requireNonNull(
                        defaultHasher.hash(password), "the default hasher returned null");
        return prefix + hash;
    }

    @Override
    public boolean matches(CharSequence password, String encoded) {
        Objects.requireNonNull(password, "password");
        Prefixed prefixed = parse(encoded);
        return prefixed.hasher().matches(password, prefixed.rest());
    }

    @Override
    public String toString() {
        return "DelegatingPasswordHasher[default=" + defaultId + ", ids=" + ids + "]";
    }

    private Prefixed parse(String encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.isEmpty() || encoded.charAt(0) != '{') {
            throw new IllegalArgumentException(
                    "malformed stored password hash: expected a prefix in braces");
        }

        int closingBrace = -1;
        int last = Math.min(encoded.length() - 1, 101);

        for (int i = 1; i <= last; i++) {
            if (encoded.charAt(i) == '}') {
                closingBrace = i;
                break;
            }
        }

        if (closingBrace < 0) {
            throw new IllegalArgumentException(
                    "malformed stored password hash: no closing brace within the first 102"
                            + " characters");
        }

        String id = encoded.substring(1, closingBrace);
        PasswordHasher hasher = hashers.get(id);
        if (hasher == null) {
            throw new IllegalArgumentException(
                    "malformed stored password hash: the prefix in braces is not a configured one");
        }

        return new Prefixed(hasher, encoded.substring(closingBrace + 1));
    }

    private record Prefixed(PasswordHasher hasher, String rest) {}
}
