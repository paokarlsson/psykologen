package se.olaslab.psykologen.platform.util;

/** Skiljer på fel som loggningen kan svälja och sådana som måste kastas vidare. */
final class Failures {
    private Failures() {}

    static void rethrowIfFatal(Throwable e) {
        if (e instanceof VirtualMachineError virtualMachineError
                && !(virtualMachineError instanceof StackOverflowError)) {
            throw virtualMachineError;
        }
    }
}
