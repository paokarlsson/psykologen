package se.olaslab.psykologen.platform.util;

import java.io.OutputStream;
import java.lang.System.Logger.Level;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Vad som loggas. */
public record LoggingSettings(Map<String, Level> levels, OutputStream output, ZoneId zone) {
    public LoggingSettings(Map<String, Level> levels, OutputStream output, ZoneId zone) {
        Objects.requireNonNull(levels, "levels");
        Objects.requireNonNull(output, "output");
        Objects.requireNonNull(zone, "zone");
        TreeMap<String, System.Logger.Level> map = new TreeMap<>();
        levels.forEach(
                (prefix, level) -> {
                    Objects.requireNonNull(prefix, "prefix");
                    Objects.requireNonNull(level, () -> "level for prefix '" + prefix + "'");
                    if (!prefix.isEmpty()
                            && (prefix.startsWith(".")
                                    || prefix.endsWith(".")
                                    || prefix.contains(".."))) {
                        throw new IllegalArgumentException(
                                "invalid logger-name prefix '"
                                        + prefix
                                        + "': it must not start or end with '.' or contain '..'"
                                        + " (use \"\" for the root)");
                    }

                    map.put(prefix, level);
                });
        levels = Collections.unmodifiableMap(map);
        this.levels = levels;
        this.output = output;
        this.zone = zone;
    }

    public static LoggingSettings defaults() {
        return new LoggingSettings(Map.of("", Level.INFO), System.err, ZoneId.systemDefault());
    }
}
