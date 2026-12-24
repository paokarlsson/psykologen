package se.olaslab.psykologen.platform.http;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * En kopia av ett undantag för loggen, där styrtecken i texten är utskrivna och orsakskedjan
 * begränsad.
 */
public final class LoggedThrowable extends Exception {
    private static final long serialVersionUID = 1L;
    private static final int MAX_CAUSES = 16;

    private LoggedThrowable(String message, Throwable cause, StackTraceElement[] stackTrace) {
        super(message, cause, false, true);
        setStackTrace(stackTrace);
    }

    public static Throwable of(Throwable e) {
        List<Throwable> chain = new ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Throwable cause = e;
                cause != null && chain.size() < MAX_CAUSES && seen.add(cause);
                cause = cause.getCause()) {
            chain.add(cause);
        }

        LoggedThrowable result = null;

        for (int i = chain.size() - 1; i >= 0; i--) {
            Throwable link = chain.get(i);
            result = new LoggedThrowable(describe(link), result, link.getStackTrace());
        }

        return result;
    }

    public static String describe(Throwable e) {
        String message;
        try {
            message = e.getMessage();
        } catch (RuntimeException unavailable) {
            message = "(message unavailable)";
        }

        String type = Syntax.escape(e.getClass().getName());
        return message == null ? type : type + ": " + Syntax.escape(message);
    }

    @Override
    public String toString() {
        return getMessage();
    }
}
