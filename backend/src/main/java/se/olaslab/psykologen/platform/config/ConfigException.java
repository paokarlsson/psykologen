package se.olaslab.psykologen.platform.config;

import java.util.List;

/** Alla fel i konfigurationen på en gång, ett per rad. */
public final class ConfigException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final ConfigProblem[] problems;

    ConfigException(String what, List<ConfigProblem> problems) {
        super(message(what, problems));
        if (problems.isEmpty()) {
            throw new IllegalArgumentException("a ConfigException needs at least one problem");
        }

        this.problems = problems.toArray(ConfigProblem[]::new);
    }

    private static String message(String what, List<ConfigProblem> problems) {
        StringBuilder out =
                new StringBuilder(
                        what
                                + " has "
                                + problems.size()
                                + " problem"
                                + (problems.size() == 1 ? "" : "s")
                                + ":");

        for (ConfigProblem problem : problems) {
            out.append("\n  - ").append(problem.message());
        }

        return out.toString();
    }
}
