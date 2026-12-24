package se.olaslab.psykologen.platform.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;

/** Den färdiga konfigurationen. {@link #bind} läser den till appens egna typer. */
public final class Config {
    public static final String MASK = "******";
    private final Map<String, Entry> entries;

    private Config(Map<String, Entry> map) {
        entries = Collections.unmodifiableMap(new TreeMap<>(map));
    }

    public static Builder builder() {
        return new Builder();
    }

    public Optional<String> get(String key) {
        Entry entry = entries.get(Objects.requireNonNull(key, "key"));
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    public boolean isSensitive(String key) {
        Entry entry = entries.get(Objects.requireNonNull(key, "key"));
        return entry != null && entry.sensitive();
    }

    Entry entry(String key) {
        return entries.get(key);
    }

    public String describe() {
        StringBuilder out = new StringBuilder("configuration:");
        entries.forEach(
                (key, entry) ->
                        out.append('\n')
                                .append(key)
                                .append(" = ")
                                .append(entry.sensitive() ? MASK : printable(entry.value()))
                                .append("  [")
                                .append(entry.source())
                                .append(']'));
        return out.toString();
    }

    @Override
    public String toString() {
        return describe();
    }

    public <T> T bind(String prefix, Function<? super Section, ? extends T> binder) {
        Objects.requireNonNull(prefix, "prefix");
        Objects.requireNonNull(binder, "binder");
        List<ConfigProblem> problems = Collections.synchronizedList(new ArrayList<>());
        Section section = new Section(this, prefix, problems);

        T result;
        try {
            result = binder.apply(section);
        } catch (RuntimeException e) {
            var found = List.copyOf(problems);
            if (found.isEmpty()) {
                throw e;
            }

            throw new ConfigException(what(prefix), found);
        } finally {
            section.close();
        }

        var configProblems = List.copyOf(problems);
        if (!configProblems.isEmpty()) {
            throw new ConfigException(what(prefix), configProblems);
        }

        return result;
    }

    private static String what(String key) {
        return key.isEmpty()
                ? "the configuration binding"
                : "the configuration binding of '" + key + "'";
    }

    static String printable(String text) {
        return text.replace("\r", "\\r").replace("\n", "\\n");
    }

    public static final class Builder {
        private final List<Source> sources = new ArrayList<>();
        private final List<Predicate<String>> sensitivePredicates = new ArrayList<>();

        private Builder() {}

        public Builder add(Source source) {
            sources.add(Objects.requireNonNull(source, "source"));
            return this;
        }

        public Builder sensitive(Predicate<String> isSensitive) {
            sensitivePredicates.add(Objects.requireNonNull(isSensitive, "isSensitive"));
            return this;
        }

        public Config build() {
            List<ConfigProblem> problems = new ArrayList<>();
            Map<Source, Map<String, String>> loaded = new LinkedHashMap<>();

            for (Source source : sources) {
                if (!loaded.containsKey(source)) {
                    loaded.put(source, source.load(problems));
                }
            }

            TreeMap<String, Placeholders.Raw> raw = new TreeMap<>();

            for (Source source : sources) {
                put(raw, loaded.get(source), source);
            }

            Predicate<String> sensitive = this::isSensitive;
            var resolvedValues = Placeholders.resolveAll(raw, sensitive, problems);
            if (!problems.isEmpty()) {
                throw new ConfigException("the configuration", problems);
            }

            TreeMap<String, Entry> merged = new TreeMap<>();
            resolvedValues.forEach(
                    (key, resolved) ->
                            merged.put(
                                    key,
                                    new Entry(
                                            resolved.value(),
                                            raw.get(key).source(),
                                            resolved.tainted())));
            return new Config(merged);
        }

        private boolean isSensitive(String name) {
            for (var sensitivePredicate : sensitivePredicates) {
                if (sensitivePredicate.test(name)) {
                    return true;
                }
            }

            return false;
        }

        private static void put(
                Map<String, Placeholders.Raw> target, Map<String, String> values, Source source) {
            values.forEach(
                    (key, value) ->
                            target.put(key, new Placeholders.Raw(value, source.description())));
        }
    }

    record Entry(String value, String source, boolean sensitive) {}
}
