package se.olaslab.psykologen.platform.config;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/** En del av konfigurationen under ett gemensamt prefix, som den läses i {@link Config#bind}. */
public final class Section {
    private final Config config;
    private final String prefix;
    private final List<ConfigProblem> problems;
    private volatile boolean closed;

    Section(Config config, String prefix, List<ConfigProblem> problems) {
        this.config = config;
        this.prefix = prefix;
        this.problems = problems;
    }

    void close() {
        closed = true;
    }

    public String fullKey(String key) {
        Source.checkKey(key);
        return prefix.isEmpty() ? key : prefix + "." + key;
    }

    public <T> T value(String key, Converter<T> converter) {
        return read(key, converter, null, true);
    }

    public boolean booleanValue(String key) {
        return unbox(value(key, Converter.BOOLEAN), false);
    }

    public Path path(String key) {
        return value(key, Converter.PATH);
    }

    private <T> T read(String key, Converter<T> converter, T value, boolean required) {
        checkOpen();
        Objects.requireNonNull(converter, "converter");
        String fullKey = fullKey(key);
        Config.Entry entry = config.entry(fullKey);
        if (entry == null) {
            if (required) {
                problems.add(new ConfigProblem.MissingKey(fullKey, converter.type()));
            }

            return value;
        }

        try {
            return converter.convert(entry.value());
        } catch (RuntimeException e) {
            problems.add(
                    entry.sensitive()
                            ? new ConfigProblem.InvalidValue(
                                    fullKey, converter.type(), entry.source(), "******", "")
                            : new ConfigProblem.InvalidValue(
                                    fullKey,
                                    converter.type(),
                                    entry.source(),
                                    Config.printable(entry.value()),
                                    e.getMessage() == null
                                            ? e.getClass().getSimpleName()
                                            : e.getMessage()));
            return value;
        }
    }

    private static <T> T unbox(T value, T unboxed) {
        return (value == null ? unboxed : value);
    }

    private void checkOpen() {
        if (closed) {
            throw new IllegalStateException(
                    "this section belongs to a binding that has finished; read values inside the"
                            + " binding function");
        }
    }
}
