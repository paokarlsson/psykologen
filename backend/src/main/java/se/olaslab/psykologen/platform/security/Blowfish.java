package se.olaslab.psykologen.platform.security;

import java.math.BigInteger;
import java.util.Arrays;

/** Blowfish-chiffret, så som BCrypt använder det. */
final class Blowfish {
    static final int P_WORDS = 18;
    static final int S_WORDS = 1024;
    private static final int[] NO_SALT = new int[4];
    private final int[] p = Arrays.copyOf(Pi.WORDS, P_WORDS);
    private final int[] s = Arrays.copyOfRange(Pi.WORDS, P_WORDS, P_WORDS + S_WORDS);

    private Blowfish() {}

    static Blowfish initial() {
        return new Blowfish();
    }

    static int[] keyWords(byte[] key, boolean zeroTerminated) {
        int keyLength = key.length + (zeroTerminated ? 1 : 0);
        if (keyLength == 0) {
            throw new IllegalArgumentException("key must not be empty");
        }

        int[] result = new int[P_WORDS];
        int pos = 0;

        for (int i = 0; i < P_WORDS; i++) {
            int word = 0;

            for (int j = 0; j < 4; j++) {
                int b = pos < key.length ? key[pos] & 255 : 0;
                word = word << 8 | b;
                pos = pos + 1 == keyLength ? 0 : pos + 1;
            }

            result[i] = word;
        }

        return result;
    }

    void expandKey(int[] key) {
        expandKey(key, NO_SALT);
    }

    void expandKey(int[] key, int[] salt) {
        for (int i = 0; i < P_WORDS; i++) {
            p[i] = p[i] ^ key[i];
        }

        long block = replace(p, 0L, salt, 0);
        replace(s, block, salt, P_WORDS);
    }

    private long replace(int[] words, long block, int[] salt, int offset) {
        for (int i = 0; i < words.length; i += 2) {
            int saltIndex = offset + i & 3;
            block =
                    encrypt(
                            (int) (block >>> 32) ^ salt[saltIndex],
                            (int) block ^ salt[saltIndex + 1]);
            words[i] = (int) (block >>> 32);
            words[i + 1] = (int) block;
        }

        return block;
    }

    void encrypt(int[] data, int offset) {
        long block = encrypt(data[offset], data[offset + 1]);
        data[offset] = (int) (block >>> 32);
        data[offset + 1] = (int) block;
    }

    private long encrypt(int left, int right) {
        int[] p = this.p;
        int[] s = this.s;
        int l = left ^ p[0];
        int r = right;

        for (int i = 1; i < P_WORDS - 1; i += 2) {
            r ^= f(s, l) ^ p[i];
            l ^= f(s, r) ^ p[i + 1];
        }

        r ^= p[P_WORDS - 1];
        return (long) r << 32 | l & 4294967295L;
    }

    private static int f(int[] s, int x) {
        return (s[x >>> 24] + s[256 | x >>> 16 & 0xFF] ^ s[512 | x >>> 8 & 0xFF])
                + s[768 | x & 0xFF];
    }

    void clear() {
        Arrays.fill(p, 0);
        Arrays.fill(s, 0);
    }

    private static final class Pi {
        private static final int GUARD_BITS = 64;
        static final int[] WORDS = fraction(P_WORDS + S_WORDS);

        static int[] fraction(int wordCount) {
            int bitCount = wordCount * 32;
            BigInteger unit = BigInteger.ONE.shiftLeft(bitCount + GUARD_BITS);
            BigInteger pi =
                    arctanOfInverse(5, unit)
                            .shiftLeft(4)
                            .subtract(arctanOfInverse(239, unit).shiftLeft(2));
            BigInteger fraction =
                    pi.subtract(unit.multiply(BigInteger.valueOf(3L))).shiftRight(GUARD_BITS);
            int[] result = new int[wordCount];

            for (int i = 0; i < wordCount; i++) {
                result[i] = fraction.shiftRight(bitCount - 32 * (i + 1)).intValue();
            }

            return result;
        }

        private static BigInteger arctanOfInverse(int inverse, BigInteger unit) {
            BigInteger square = BigInteger.valueOf((long) inverse * inverse);
            BigInteger power = unit.divide(BigInteger.valueOf(inverse));
            BigInteger result = power;

            for (int i = 1; power.signum() != 0; i++) {
                power = power.divide(square);
                BigInteger term = power.divide(BigInteger.valueOf(2L * i + 1L));
                result = (i & 1) == 1 ? result.subtract(term) : result.add(term);
            }

            return result;
        }
    }
}
