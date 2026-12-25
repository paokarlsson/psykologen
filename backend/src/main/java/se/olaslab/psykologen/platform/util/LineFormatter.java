package se.olaslab.psykologen.platform.util;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;

/** En loggrad: tid, nivå, tråd, logger och text. */
final class LineFormatter extends Formatter {
    private final DateTimeFormatter time;

    LineFormatter(ZoneId zoneId) {
        time = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSXXX").withZone(zoneId);
    }

    @Override
    public String format(LogRecord record) {
        StringBuilder out = new StringBuilder(128);
        out.append(time.format(record.getInstant())).append(' ');
        String level = levelName(record.getLevel());
        out.append(level).append(" ".repeat(5 - level.length())).append(" [");
        escape(threadName(record), out);
        out.append("] ");
        escape(record.getLoggerName() == null ? "" : record.getLoggerName(), out);
        out.append(" : ");
        escape(formatMessage(record), out);
        out.append(System.lineSeparator());
        Throwable thrown = record.getThrown();
        if (thrown != null) {
            out.append(stackTrace(thrown));
        }

        return out.toString();
    }

    static String levelName(Level level) {
        int value = level == null ? Level.INFO.intValue() : level.intValue();
        if (value >= Level.SEVERE.intValue()) {
            return "ERROR";
        }

        if (value >= Level.WARNING.intValue()) {
            return "WARN";
        }

        if (value >= Level.INFO.intValue()) {
            return "INFO";
        }

        return value >= Level.FINE.intValue() ? "DEBUG" : "TRACE";
    }

    private static String threadName(LogRecord logRecord) {
        Thread current = Thread.currentThread();
        if (current.threadId() != logRecord.getLongThreadID()) {
            return "thread-" + logRecord.getLongThreadID();
        }

        return !current.getName().isEmpty()
                ? current.getName()
                : (current.isVirtual() ? "virtual-" : "thread-") + current.threadId();
    }

    private static String stackTrace(Throwable e) {
        String text = printed(e);
        StringBuilder out = new StringBuilder(text.length() + 64);

        for (String part : text.split("\\r\\n|\\r|\\n")) {
            out.append('\t');
            escape(part, out);
            out.append(System.lineSeparator());
        }

        return out.toString();
    }

    private static String printed(Throwable e) {
        StringWriter stringWriter = new StringWriter();

        try (PrintWriter printWriter = new PrintWriter(stringWriter)) {
            e.printStackTrace(printWriter);
        } catch (Throwable e2) {
            Failures.rethrowIfFatal(e2);
            return e.getClass().getName() + " " + MessageFormatter.marker("printStackTrace()", e2);
        }

        return stringWriter.toString();
    }

    static void escape(String text, StringBuilder out) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                out.append("\\n");
            } else if (c == '\r') {
                out.append("\\r");
            } else if ((!Character.isISOControl(c) || c == '\t') && c != 8232 && c != 8233) {
                out.append(c);
            } else {
                out.append(String.format("\\u%04x", Integer.valueOf(c)));
            }
        }
    }
}
