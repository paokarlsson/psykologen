package se.olaslab.psykologen.platform.util;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

/** Skriver loggrader till en ström. */
final class LineHandler extends Handler {
    private final OutputStream out;

    LineHandler(OutputStream out, LineFormatter lineFormatter) {
        this.out = out;
        setFormatter(lineFormatter);
        setLevel(Level.ALL);
    }

    @Override
    public void publish(LogRecord record) {
        if (record != null && isLoggable(record)) {
            String line;
            try {
                line = getFormatter().format(record);
            } catch (Throwable e) {
                Failures.rethrowIfFatal(e);
                reportError(
                        null,
                        (e instanceof Exception formatFailure
                                ? formatFailure
                                : new RuntimeException(e)),
                        5);
                return;
            }

            synchronized (this) {
                try {
                    if (out instanceof PrintStream printStream) {
                        printStream.print(line);
                        printStream.flush();
                    } else {
                        out.write(line.getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    }
                } catch (RuntimeException | IOException e) {
                    reportError(null, e, 1);
                }
            }
        }
    }

    @Override
    public synchronized void flush() {
        try {
            out.flush();
        } catch (IOException e) {
            reportError(null, e, 2);
        }
    }

    @Override
    public void close() {
        flush();
    }
}
