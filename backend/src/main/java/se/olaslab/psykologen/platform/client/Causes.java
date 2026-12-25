package se.olaslab.psykologen.platform.client;

import java.io.IOException;
import java.net.SocketException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import javax.net.ssl.SSLException;

/** Beskriver nätverksfel utan att ta med text som kan innehålla hemligheter. */
final class Causes {
    private static final int MAX_CHECKED = 64;
    private static final int MAX_COPIED = 16;
    private static final int MAX_TEXT = 300;

    private Causes() {}

    static boolean textIsSafe(Throwable e, List<String> secrets) {
        boolean knownType =
                e instanceof SocketException
                        || e instanceof SSLException
                        || e instanceof HttpTimeoutException;
        return knownType && quotesNone(e, secrets);
    }

    static boolean quotesNone(Throwable e, List<String> secrets) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Throwable> queue = new ArrayDeque<>();
        queue.add(e);

        while (!queue.isEmpty()) {
            Throwable current = queue.poll();
            if (seen.add(current)) {
                if (seen.size() > MAX_CHECKED) {
                    return false;
                }

                String text;
                try {
                    text =
                            current.getMessage()
                                    + " "
                                    + current.getLocalizedMessage()
                                    + " "
                                    + current;
                } catch (RuntimeException unreadable) {
                    return false;
                }

                for (String secret : secrets) {
                    if (!secret.isEmpty() && text.contains(secret)) {
                        return false;
                    }
                }

                if (current.getCause() != null) {
                    queue.add(current.getCause());
                }

                Collections.addAll(queue, current.getSuppressed());
            }
        }

        return true;
    }

    static Throwable withoutText(Throwable e) {
        var chain = chain(e);
        IOException result = null;

        for (int i = chain.size() - 1; i >= 0; i--) {
            Throwable link = chain.get(i);
            IOException copy =
                    new IOException(
                            link.getClass().getName()
                                    + " (its text is left out: it can quote what the server sent)",
                            result);
            copy.setStackTrace(link.getStackTrace());
            result = copy;
        }

        return result;
    }

    static String describe(Throwable e, boolean withText) {
        String name = e.getClass().getName();
        if (!withText) {
            var chain = chain(e);
            return chain.size() == 1
                    ? name
                    : name + ", caused by " + (chain.getLast()).getClass().getName();
        }

        String message = e.getMessage();
        return message != null && !message.isBlank()
                ? name + ": " + Text.limit(Text.ascii(message), MAX_TEXT)
                : name;
    }

    private static List<Throwable> chain(Throwable e) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Throwable> chain = new ArrayList<>();

        for (Throwable cause = e;
                cause != null && chain.size() < MAX_COPIED && seen.add(cause);
                cause = cause.getCause()) {
            chain.add(cause);
        }

        return chain;
    }
}
