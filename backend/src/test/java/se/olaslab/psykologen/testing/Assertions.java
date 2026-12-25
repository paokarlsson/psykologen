package se.olaslab.psykologen.testing;

import java.util.Objects;

/** Kontrollerna testerna använder. Ett fel är ett {@link AssertionError}. */
public final class Assertions {

    private Assertions() {
    }

    public static void assertTrue(boolean condition) {
        assertTrue(condition, "väntade true");
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertFalse(boolean condition) {
        assertTrue(!condition, "väntade false");
    }

    public static void assertFalse(boolean condition, String message) {
        assertTrue(!condition, message);
    }

    public static void assertNull(Object actual) {
        assertTrue(actual == null, "väntade null men fick <" + actual + ">");
    }

    public static void assertNotNull(Object actual) {
        assertTrue(actual != null, "väntade något annat än null");
    }

    public static void assertEquals(Object expected, Object actual) {
        assertEquals(expected, actual, "fel värde");
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": väntade <" + expected + "> men fick <" + actual + ">");
        }
    }

    public static void assertEquals(double expected, double actual, double tolerance) {
        assertTrue(Math.abs(expected - actual) <= tolerance,
                "väntade <" + expected + "> men fick <" + actual + ">");
    }

    public static void assertSame(Object expected, Object actual) {
        assertTrue(expected == actual, "väntade samma objekt: <" + expected + "> men fick <" + actual + ">");
    }

    public static <T extends Throwable> T assertThrows(Class<T> type, Suite.Body body) {
        try {
            body.run();
        } catch (Throwable e) {
            if (type.isInstance(e)) {
                return type.cast(e);
            }
            throw new AssertionError("väntade " + type.getName() + " men fick " + e, e);
        }
        throw new AssertionError("väntade " + type.getName() + " men inget kastades");
    }
}
