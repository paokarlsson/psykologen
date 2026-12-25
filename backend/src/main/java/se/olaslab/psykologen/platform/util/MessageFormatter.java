package se.olaslab.psykologen.platform.util;

/** Sätter in parametrarna i en loggtext. */
final class MessageFormatter {
    private MessageFormatter() {}

    static String marker(String name, Throwable e) {
        Failures.rethrowIfFatal(e);
        return "[" + name + " threw " + e.getClass().getName() + "]";
    }
}
