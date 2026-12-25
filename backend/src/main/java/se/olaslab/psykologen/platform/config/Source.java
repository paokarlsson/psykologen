package se.olaslab.psykologen.platform.config;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeMap;

/** En källa till konfiguration: en map, en properties-fil eller argument. */
public final class Source {
    private final String description;
    private final Loader loader;

    private Source(String description, Loader loader) {
        this.description = description;
        this.loader = loader;
    }

    public String description() {
        return description;
    }

    @Override
    public String toString() {
        return description;
    }

    Map<String, String> load(List<ConfigProblem> configProblems) {
        return loader.load(configProblems);
    }

    public static Source map(String name, Map<String, String> map) {
        Objects.requireNonNull(name, "name");
        TreeMap<String, String> sorted = new TreeMap<>(Map.copyOf(map));
        sorted.keySet().forEach(Source::checkKey);
        var values = Collections.unmodifiableMap(sorted);
        return new Source("map " + name, configProblems -> values);
    }

    public static Source optionalFile(Path path) {
        Path normalize = path.toAbsolutePath().normalize();
        return new Source(
                "optional file " + normalize,
                configProblems -> readProperties(normalize, true, configProblems));
    }

    private static Map<String, String> readProperties(
            Path path, boolean optional, List<ConfigProblem> configProblems) {
        String source = (optional ? "optional file " : "file ") + path;
        Properties properties = new Properties();

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            skipByteOrderMark(reader);
            properties.load(reader);
        } catch (NoSuchFileException e) {
            if (!optional) {
                configProblems.add(
                        new ConfigProblem.SourceError(source, "file not found: " + path));
            }

            return Map.of();
        } catch (CharacterCodingException e) {
            configProblems.add(new ConfigProblem.SourceError(source, "not valid UTF-8: " + path));
            return Map.of();
        } catch (IllegalArgumentException | IOException e) {
            configProblems.add(
                    new ConfigProblem.SourceError(source, "cannot read " + path + ": " + e));
            return Map.of();
        }

        TreeMap<String, String> result = new TreeMap<>();

        for (String key : properties.stringPropertyNames()) {
            if (key.isBlank()) {
                configProblems.add(new ConfigProblem.SourceError(source, "blank key"));
            } else {
                result.put(key, properties.getProperty(key));
            }
        }

        return result;
    }

    private static void skipByteOrderMark(BufferedReader bufferedReader) throws IOException {
        bufferedReader.mark(1);
        if (bufferedReader.read() != 65279) {
            bufferedReader.reset();
        }
    }

    public static Source arguments(String... arguments) {
        return arguments(List.of(arguments));
    }

    public static Source arguments(List<String> arguments) {
        var copy = List.copyOf(arguments);
        String source = "arguments";
        return new Source(
                source,
                configProblems -> {
                    TreeMap<String, String> map = new TreeMap<>();

                    for (int i = 0; i < copy.size(); i++) {
                        String argument = copy.get(i);
                        if (argument.equals("--")) {
                            break;
                        }

                        if (argument.startsWith("--")) {
                            int equalsSign = argument.indexOf('=');
                            if (equalsSign < 0) {
                                configProblems.add(
                                        new ConfigProblem.SourceError(
                                                source,
                                                "argument '" + argument + "' has no '=value'"));
                            } else {
                                String key = argument.substring(2, equalsSign);
                                if (key.isBlank()) {
                                    configProblems.add(
                                            new ConfigProblem.SourceError(
                                                    source,
                                                    "argument at position "
                                                            + i
                                                            + " has an empty key"));
                                } else {
                                    map.put(key, argument.substring(equalsSign + 1));
                                }
                            }
                        }
                    }

                    return map;
                });
    }

    static String checkKey(String key) {
        Objects.requireNonNull(key, "key");
        if (key.isBlank()) {
            throw new IllegalArgumentException("a configuration key must not be blank");
        }

        return key;
    }

    @FunctionalInterface
    interface Loader {
        Map<String, String> load(List<ConfigProblem> configProblems);
    }
}
