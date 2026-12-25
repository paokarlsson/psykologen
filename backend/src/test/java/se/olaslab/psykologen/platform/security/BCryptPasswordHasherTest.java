package se.olaslab.psykologen.platform.security;

import static se.olaslab.psykologen.testing.Assertions.assertFalse;
import static se.olaslab.psykologen.testing.Assertions.assertThrows;
import static se.olaslab.psykologen.testing.Assertions.assertTrue;
import static se.olaslab.psykologen.testing.Suite.suite;
import static se.olaslab.psykologen.testing.Suite.test;

import se.olaslab.psykologen.testing.Suite;

public final class BCryptPasswordHasherTest {

    private BCryptPasswordHasherTest() {
    }

    public static Suite tests() {
        return suite("BCryptPasswordHasherTest",
                test("kandaHasharStammer", BCryptPasswordHasherTest::kandaHasharStammer),
                test("nyHashFungerarOchHarEgetSalt", BCryptPasswordHasherTest::nyHashFungerarOchHarEgetSalt),
                test("trasigHashAvvisas", BCryptPasswordHasherTest::trasigHashAvvisas));
    }

    /** Publicerade testvärden från crypt_blowfish och jBCrypt. */
    static void kandaHasharStammer() {
        var hasher = BCryptPasswordHasher.defaults();

        assertTrue(hasher.matches("U*U", "$2a$05$CCCCCCCCCCCCCCCCCCCCC.E5YPO9kmyuRGyh0XouQYb4YMJKvyOeW"));
        assertTrue(hasher.matches("U*U*", "$2a$05$CCCCCCCCCCCCCCCCCCCCC.VGOzA784oUp/Z0DY336zx7pLYAy0lwK"));
        assertTrue(hasher.matches("abc", "$2a$06$If6bvum7DFjUnE9p2uDeDu0YHzrHM6tf.iqN8.yx.jNN1ILEf7h0i"));
        assertFalse(hasher.matches("abd", "$2a$06$If6bvum7DFjUnE9p2uDeDu0YHzrHM6tf.iqN8.yx.jNN1ILEf7h0i"));
    }

    static void nyHashFungerarOchHarEgetSalt() {
        var hasher = BCryptPasswordHasher.defaults();
        String hash = hasher.hash("lösenord med å");

        assertTrue(hasher.matches("lösenord med å", hash));
        assertFalse(hasher.matches("lösenord med a", hash));
        assertFalse(hash.equals(hasher.hash("lösenord med å")));
    }

    static void trasigHashAvvisas() {
        var hasher = BCryptPasswordHasher.defaults();

        assertThrows(IllegalArgumentException.class, () -> hasher.matches("abc", "$2a$06$kort"));
    }
}
