package se.olaslab.psykologen.platform.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Byter ut {@code ${nyckel}} och {@code ${nyckel:standard}} i värden. */
final class Placeholders {
    private static final Resolved FAILED = new Resolved("", false);
    private final Map<String, Raw> raw;
    private final Predicate<String> sensitive;
    private final List<ConfigProblem> problems;
    private final Map<String, Resolved> done = new HashMap<>();
    private final List<String> stack = new ArrayList<>();

    private Placeholders(
            Map<String, Raw> raw, Predicate<String> sensitive, List<ConfigProblem> problems) {
        this.raw = raw;
        this.sensitive = sensitive;
        this.problems = problems;
    }

    static Map<String, Resolved> resolveAll(
            Map<String, Raw> raw, Predicate<String> sensitive, List<ConfigProblem> problems) {
        Placeholders placeholders = new Placeholders(raw, sensitive, problems);
        Map<String, Resolved> result = new HashMap<>();

        for (String name : raw.keySet()) {
            Resolved resolved = placeholders.resolve(name);
            if (resolved != FAILED) {
                result.put(name, resolved);
            }
        }

        return result;
    }

    private Resolved resolve(String key) {
        Resolved result = done.get(key);
        if (result != null) {
            return result;
        }

        int cycleStart = stack.indexOf(key);
        if (cycleStart >= 0) {
            List<CharSequence> cycle = new ArrayList<>(stack.subList(cycleStart, stack.size()));
            cycle.add(key);
            String first = stack.get(cycleStart);
            problems.add(
                    new ConfigProblem.PlaceholderError(
                            first,
                            this.raw.get(first).source(),
                            "placeholder cycle " + String.join(" -> ", cycle)));
            return FAILED;
        }

        stack.add(key);
        Raw raw = this.raw.get(key);
        Resolved expanded = expand(raw.value(), key, raw.source());
        stack.removeLast();
        Resolved resolved =
                expanded == FAILED
                        ? FAILED
                        : new Resolved(expanded.value(), expanded.tainted() || sensitive.test(key));
        done.put(key, resolved);
        return resolved;
    }

    private Resolved expand(String text, String key, String source) {
        StringBuilder out = new StringBuilder();
        boolean ok = true;
        boolean tainted = false;
        int pos = 0;

        while (pos < text.length()) {
            if (text.startsWith("$${", pos)) {
                out.append("${");
                pos += 3;
            } else if (!text.startsWith("${", pos)) {
                out.append(text.charAt(pos));
                pos++;
            } else {
                int closing = closingBrace(text, pos + 2);
                if (closing < 0) {
                    problems.add(
                            new ConfigProblem.PlaceholderError(
                                    key,
                                    source,
                                    "unclosed placeholder '${' at position "
                                            + pos
                                            + " (write $${ for a literal ${)"));
                    return FAILED;
                }

                String content = text.substring(pos + 2, closing);
                int colon = content.indexOf(':');
                String name = colon < 0 ? content : content.substring(0, colon);
                if (name.isBlank() || name.contains("${") || name.contains("}")) {
                    problems.add(
                            new ConfigProblem.PlaceholderError(
                                    key,
                                    source,
                                    "invalid placeholder name '"
                                            + shown(key, name)
                                            + "' at position "
                                            + pos));
                    ok = false;
                } else if (raw.containsKey(name)) {
                    Resolved referenced = resolve(name);
                    if (referenced == FAILED) {
                        ok = false;
                    } else {
                        out.append(referenced.value());
                        tainted |= referenced.tainted();
                    }
                } else if (colon >= 0) {
                    Resolved fallback = expand(content.substring(colon + 1), key, source);
                    if (fallback == FAILED) {
                        ok = false;
                    } else {
                        out.append(fallback.value());
                        tainted |= fallback.tainted();
                    }
                } else {
                    problems.add(
                            new ConfigProblem.PlaceholderError(
                                    key,
                                    source,
                                    "placeholder ${"
                                            + shown(key, name)
                                            + "} has no value and no default"));
                    ok = false;
                }

                pos = closing + 1;
            }
        }

        return ok ? new Resolved(out.toString(), tainted) : FAILED;
    }

    private String shown(String key, String name) {
        return sensitive.test(key) ? "******" : name;
    }

    private static int closingBrace(String text, int start) {
        int depth = 0;
        int pos = start;

        while (pos < text.length()) {
            if (text.startsWith("$${", pos)) {
                pos += 3;
            } else if (text.startsWith("${", pos)) {
                depth++;
                pos += 2;
            } else if (text.charAt(pos) == '}') {
                if (depth == 0) {
                    return pos;
                }

                depth--;
                pos++;
            } else {
                pos++;
            }
        }

        return -1;
    }

    record Raw(String value, String source) {}

    record Resolved(String value, boolean tainted) {}
}
