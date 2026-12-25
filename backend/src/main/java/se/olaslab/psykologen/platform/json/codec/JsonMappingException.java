package se.olaslab.psykologen.platform.json.codec;

import java.util.List;

/** JSON som inte passar typen, med alla fel. */
public final class JsonMappingException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public static final int MAX_MESSAGE = 2000;
    private final List<JsonProblem> problems;
    private final int problemCount;

    JsonMappingException(List<JsonProblem> problems) {
        this(problems, problems.size());
    }

    JsonMappingException(List<JsonProblem> problems, int problemCount) {
        super(summary(problems), null, false, true);
        this.problems = List.copyOf(problems);
        this.problemCount = problemCount;
    }

    public List<JsonProblem> problems() {
        return problems;
    }

    public int problemCount() {
        return problemCount;
    }

    private static String summary(List<JsonProblem> problems) {
        int total = problems.size();
        StringBuilder out =
                new StringBuilder(
                        total > 100
                                ? "more than 100 problems: "
                                : total + (total == 1 ? " problem: " : " problems: "));

        for (int i = 0; i < total; i++) {
            String clean = Messages.clean((problems.get(i)).toString(), MAX_MESSAGE);
            String separator = i == 0 ? "" : "; ";
            int omitted = total - i - 1;
            if (out.length() + separator.length() + clean.length() + (omitted > 0 ? 20 : 0)
                    > MAX_MESSAGE) {
                String suffix = omitted > 0 ? "; ... (" + omitted + " more)" : "";
                int room = MAX_MESSAGE - out.length() - separator.length() - 3 - suffix.length();
                if (room >= 20) {
                    out.append(separator).append(clean, 0, room).append("...").append(suffix);
                } else {
                    out.append("; ... (").append(total - i).append(" more)");
                }

                return out.toString();
            }

            out.append(separator).append(clean);
        }

        return out.toString();
    }
}
