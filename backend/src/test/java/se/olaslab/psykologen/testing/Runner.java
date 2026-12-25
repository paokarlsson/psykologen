package se.olaslab.psykologen.testing;

import java.io.PrintStream;
import java.util.List;

/** Kör testsviterna i ordning och skriver ut ett resultat per test. */
public final class Runner {

    private final PrintStream out;
    private int passed;
    private int failed;

    private Runner(PrintStream out) {
        this.out = out;
    }

    /** Sant om alla tester gick igenom, och minst ett kördes. */
    public static boolean run(List<Suite> suites, PrintStream out) {
        var runner = new Runner(out);
        long start = System.nanoTime();
        suites.forEach(runner::run);
        out.printf("%d tester, %d ok, %d fel (%d ms)%n", runner.passed + runner.failed, runner.passed,
                runner.failed, millisSince(start));
        return runner.failed == 0 && runner.passed > 0;
    }

    private void run(Suite suite) {
        out.println(suite.name());
        // Går uppstarten fel körs inga tester, men städningen körs ändå: något kan ha hunnit starta.
        if (attempt("beforeAll", suite.before(), false)) {
            suite.tests().forEach(test -> attempt(test.name(), test.body(), true));
        }
        attempt("afterAll", suite.after(), false);
    }

    private boolean attempt(String name, Suite.Body body, boolean isTest) {
        long start = System.nanoTime();
        try {
            body.run();
        } catch (Throwable e) {
            failed++;
            out.printf("  FEL  %s (%d ms)%n", name, millisSince(start));
            e.printStackTrace(out);
            return false;
        }
        if (isTest) {
            passed++;
            out.printf("  ok   %s (%d ms)%n", name, millisSince(start));
        }
        return true;
    }

    private static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
