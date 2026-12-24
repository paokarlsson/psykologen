package se.olaslab.psykologen.platform.security;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Objects;

/** Lösenordshashar med BCrypt. */
public final class BCryptPasswordHasher implements PasswordHasher {
    public static final int MIN_COST = 4;
    public static final int MAX_COST = 31;
    public static final int DEFAULT_COST = 10;
    public static final int MAX_PASSWORD_BYTES = 72;
    private static final int SALT_START = 7;
    private static final int ENCODED_CHARS = 60;
    private static final String MALFORMED = "malformed stored password hash: ";
    private final int cost;
    private final SecureRandom random = new SecureRandom();

    private BCryptPasswordHasher(int cost) {
        this.cost = cost;
    }

    public static BCryptPasswordHasher defaults() {
        return new BCryptPasswordHasher(DEFAULT_COST);
    }

    @Override
    public String hash(CharSequence password) {
        Objects.requireNonNull(password, "password");
        byte[] passwordBytes = acceptedBytes(password);
        if (passwordBytes == null) {
            throw new IllegalArgumentException(
                    "password must be 1 to 72 bytes of UTF-8 without U+0000 (and no lone"
                            + " surrogate)");
        }

        byte[] salt = new byte[16];
        random.nextBytes(salt);

        String result;
        try {
            result = BCrypt.format('a', cost, salt, passwordBytes);
        } finally {
            Arrays.fill(passwordBytes, (byte) 0);
        }

        return result;
    }

    @Override
    public boolean matches(CharSequence password, String encoded) {
        Objects.requireNonNull(password, "password");
        Stored stored = Stored.parse(encoded);
        byte[] passwordBytes = acceptedBytes(password);
        if (passwordBytes == null) {
            return false;
        }

        byte[] hash = null;

        boolean isEqual;
        try {
            hash = BCrypt.hash(passwordBytes, stored.salt(), stored.cost());
            isEqual = MessageDigest.isEqual(hash, stored.hash());
        } finally {
            Arrays.fill(passwordBytes, (byte) 0);
            if (hash != null) {
                Arrays.fill(hash, (byte) 0);
            }
        }

        return isEqual;
    }

    @Override
    public String toString() {
        return "BCryptPasswordHasher[cost=" + cost + "]";
    }

    private static byte[] acceptedBytes(CharSequence password) {
        int length = password.length();
        if (length == 0 || length > MAX_PASSWORD_BYTES) {
            return null;
        }

        for (int i = 0; i < length; i++) {
            if (password.charAt(i) == 0) {
                return null;
            }
        }

        CharsetEncoder charsetEncoder =
                StandardCharsets.UTF_8
                        .newEncoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer allocate = ByteBuffer.allocate(length * 3);

        Object result;
        try {
            CoderResult coderResult =
                    charsetEncoder.encode(CharBuffer.wrap(password), allocate, true);
            if (coderResult.isError() || coderResult.isOverflow()) {
                return null;
            }

            coderResult = charsetEncoder.flush(allocate);
            if (!coderResult.isError()
                    && !coderResult.isOverflow()
                    && allocate.position() <= MAX_PASSWORD_BYTES) {
                return Arrays.copyOf(allocate.array(), allocate.position());
            }

            result = null;
        } finally {
            Arrays.fill(allocate.array(), (byte) 0);
        }

        return (byte[]) result;
    }

    private record Stored(int cost, byte[] salt, byte[] hash) {
        static Stored parse(String encoded) {
            Objects.requireNonNull(encoded, "encoded");
            if (encoded.length() != ENCODED_CHARS) {
                throw malformed("expected exactly 60 characters");
            }

            char c = encoded.charAt(2);
            if (encoded.charAt(0) != '$'
                    || encoded.charAt(1) != '2'
                    || c != 'a' && c != 'b' && c != 'y'
                    || encoded.charAt(3) != '$') {
                throw malformed("expected $2a$, $2b$ or $2y$ at the start");
            }

            char tens = encoded.charAt(4);
            char ones = encoded.charAt(5);
            if (tens < '0' || tens > '9' || ones < '0' || ones > '9' || encoded.charAt(6) != '$') {
                throw malformed("expected the cost as two digits followed by $");
            }

            int cost = (tens - '0') * 10 + (ones - '0');
            if (cost < MIN_COST || cost > MAX_COST) {
                throw malformed("cost must be 4 to 31");
            }

            byte[] salt = BCrypt.fromBase64(encoded, SALT_START, BCrypt.SALT_BYTES);
            if (salt == null) {
                throw malformed("salt is not canonical bcrypt Base64");
            }

            byte[] hash =
                    BCrypt.fromBase64(encoded, SALT_START + BCrypt.SALT_CHARS, BCrypt.HASH_BYTES);
            if (hash == null) {
                throw malformed("hash is not canonical bcrypt Base64");
            }

            return new Stored(cost, salt, hash);
        }

        private static IllegalArgumentException malformed(String reason) {
            return new IllegalArgumentException(MALFORMED + reason);
        }
    }
}
