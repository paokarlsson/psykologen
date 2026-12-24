package se.olaslab.psykologen.platform.security;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** BCrypt enligt {@code $2a$}, {@code $2b$} och {@code $2y$}. */
final class BCrypt {
    static final int SALT_BYTES = 16;
    static final int HASH_BYTES = 23;
    static final int SALT_CHARS = 22;
    static final int MIN_COST = 4;
    static final int MAX_COST = 31;
    static final String ALPHABET =
            "./ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final byte[] VALUES = values();
    private static final byte[] MAGIC =
            "OrpheanBeholderScryDoubt".getBytes(StandardCharsets.US_ASCII);

    private BCrypt() {}

    static long rounds(int cost) {
        checkCost(cost);
        return 1L << cost;
    }

    static String format(char version, int cost, byte[] salt, byte[] password) {
        if (version != 'a' && version != 'b' && version != 'y') {
            throw new IllegalArgumentException("version must be a, b or y");
        }

        byte[] hash = hash(password, salt, cost);

        String result;
        try {
            result =
                    "$2"
                            + version
                            + "$"
                            + (cost < 10 ? "0" : "")
                            + cost
                            + "$"
                            + toBase64(salt)
                            + toBase64(hash);
        } finally {
            Arrays.fill(hash, (byte) 0);
        }

        return result;
    }

    static byte[] hash(byte[] password, byte[] salt, int cost) {
        if (salt.length != SALT_BYTES) {
            throw new IllegalArgumentException("salt must be 16 bytes");
        }

        long rounds = rounds(cost);
        int[] keyWords = Blowfish.keyWords(password, true);
        int[] saltKeyWords = Blowfish.keyWords(salt, false);
        int[] saltWords = new int[4];

        for (int i = 0; i < 4; i++) {
            saltWords[i] = word(salt, 4 * i);
        }

        int[] state = new int[6];
        byte[] output = new byte[4 * state.length];
        Blowfish blowfish = Blowfish.initial();

        byte[] result;
        try {
            blowfish.expandKey(keyWords, saltWords);

            for (long round = 0L; round < rounds; round++) {
                blowfish.expandKey(keyWords);
                blowfish.expandKey(saltKeyWords);
            }

            for (int j = 0; j < state.length; j++) {
                state[j] = word(MAGIC, 4 * j);
            }

            for (int k = 0; k < 64; k++) {
                for (int j = 0; j < state.length; j += 2) {
                    blowfish.encrypt(state, j);
                }
            }

            for (int i = 0; i < state.length; i++) {
                output[4 * i] = (byte) (state[i] >>> 24);
                output[4 * i + 1] = (byte) (state[i] >>> 16);
                output[4 * i + 2] = (byte) (state[i] >>> 8);
                output[4 * i + 3] = (byte) state[i];
            }

            result = Arrays.copyOf(output, HASH_BYTES);
        } finally {
            blowfish.clear();
            Arrays.fill(keyWords, 0);
            Arrays.fill(saltKeyWords, 0);
            Arrays.fill(saltWords, 0);
            Arrays.fill(state, 0);
            Arrays.fill(output, (byte) 0);
        }

        return result;
    }

    static String toBase64(byte[] bytes) {
        StringBuilder out = new StringBuilder((bytes.length * 4 + 2) / 3);

        for (int i = 0; i < bytes.length; i += 3) {
            int first = bytes[i] & 255;
            int second = i + 1 < bytes.length ? bytes[i + 1] & 255 : 0;
            int third = i + 2 < bytes.length ? bytes[i + 2] & 255 : 0;
            out.append(ALPHABET.charAt(first >>> 2));
            out.append(ALPHABET.charAt((first & 3) << 4 | second >>> 4));
            if (i + 1 < bytes.length) {
                out.append(ALPHABET.charAt((second & 15) << 2 | third >>> 6));
            }

            if (i + 2 < bytes.length) {
                out.append(ALPHABET.charAt(third & 63));
            }
        }

        return out.toString();
    }

    static byte[] fromBase64(CharSequence text, int start, int byteCount) {
        int charCount = (byteCount * 4 + 2) / 3;
        if (start < 0 || text.length() - start < charCount) {
            return null;
        }

        byte[] bytes = new byte[byteCount];
        int bits = 0;
        int buffer = 0;
        int length = 0;

        for (int i = 0; i < charCount; i++) {
            char c = text.charAt(start + i);
            byte b = c < VALUES.length ? VALUES[c] : -1;
            if (b < 0) {
                return null;
            }

            buffer = buffer << 6 | b;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                bytes[length++] = (byte) (buffer >>> bits);
                buffer &= (1 << bits) - 1;
            }
        }

        return buffer != 0 ? null : bytes;
    }

    private static int word(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) << 24
                | (bytes[offset + 1] & 0xFF) << 16
                | (bytes[offset + 2] & 0xFF) << 8
                | bytes[offset + 3] & 0xFF;
    }

    static void checkCost(int cost) {
        if (cost < 4 || cost > 31) {
            throw new IllegalArgumentException("cost must be 4 to 31");
        }
    }

    private static byte[] values() {
        byte[] result = new byte[128];
        Arrays.fill(result, (byte) -1);

        for (int i = 0; i < ALPHABET.length(); i++) {
            result[ALPHABET.charAt(i)] = (byte) i;
        }

        return result;
    }
}
