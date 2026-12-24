package se.olaslab.psykologen.platform.config;

import java.io.Serializable;
import java.util.Objects;

/** Ett fel i konfigurationen, med nyckel och källa när de är kända. */
public sealed interface ConfigProblem extends Serializable {
    String message();

    public record InvalidValue(
            String key, String expectedType, String source, String value, String detail)
            implements ConfigProblem {
        public InvalidValue {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(expectedType, "expectedType");
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(detail, "detail");
        }

        @Override
        public String message() {
            return "invalid value for '"
                    + key
                    + "' from "
                    + source
                    + ": expected "
                    + expectedType
                    + ", got '"
                    + value
                    + "'"
                    + (detail.isEmpty() ? "" : " (" + detail + ")");
        }
    }

    public record MissingKey(String key, String expectedType) implements ConfigProblem {
        public MissingKey {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(expectedType, "expectedType");
        }

        @Override
        public String message() {
            return "missing key '" + key + "' (expected " + expectedType + ")";
        }
    }

    public record PlaceholderError(String key, String source, String detail)
            implements ConfigProblem {
        public PlaceholderError {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(detail, "detail");
        }

        @Override
        public String message() {
            return "'" + key + "' (from " + source + "): " + detail;
        }
    }

    public record SourceError(String source, String detail) implements ConfigProblem {
        public SourceError {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(detail, "detail");
        }

        @Override
        public String message() {
            return source + ": " + detail;
        }
    }
}
