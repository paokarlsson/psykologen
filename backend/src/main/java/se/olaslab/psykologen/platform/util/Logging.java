package se.olaslab.psykologen.platform.util;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Ställer in {@link java.util.logging} för hela programmet. */
public final class Logging {
    private static final Object LOCK = new Object();
    private static LineHandler installed;
    private static final Map<Logger, Level> touched = new IdentityHashMap<>();
    private static RootSnapshot original;

    private Logging() {}

    public static void configure(LoggingSettings settings) {
        Objects.requireNonNull(settings, "settings");
        LineHandler lineHandler =
                new LineHandler(settings.output(), new LineFormatter(settings.zone()));
        synchronized (LOCK) {
            Logger logger = Logger.getLogger("");
            if (original == null) {
                original = new RootSnapshot(List.of(logger.getHandlers()), logger.getLevel());
            }

            for (Handler handler : logger.getHandlers()) {
                logger.removeHandler(handler);
            }

            if (installed != null) {
                installed.close();
            }

            restoreTouchedLevels();
            settings.levels()
                    .forEach(
                            (text, level) -> {
                                if (!text.isEmpty()) {
                                    Logger log = Logger.getLogger(text);
                                    touched.putIfAbsent(log, log.getLevel());
                                    log.setLevel(julLevel(level));
                                }
                            });
            logger.setLevel(
                    julLevel(
                            settings.levels()
                                    .getOrDefault("", java.lang.System.Logger.Level.INFO)));
            logger.addHandler(lineHandler);
            installed = lineHandler;
        }
    }

    private static void restoreTouchedLevels() {
        for (var entry : new ArrayList<>(touched.entrySet())) {
            (entry.getKey()).setLevel(entry.getValue());
        }

        touched.clear();
    }

    static Level julLevel(java.lang.System.Logger.Level level) {
        return switch (level) {
            case ALL -> Level.ALL;
            case TRACE -> Level.FINER;
            case DEBUG -> Level.FINE;
            case INFO -> Level.INFO;
            case WARNING -> Level.WARNING;
            case ERROR -> Level.SEVERE;
            case OFF -> Level.OFF;
        };
    }

    private record RootSnapshot(List<Handler> handlers, Level level) {}
}
