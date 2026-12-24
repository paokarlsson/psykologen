package se.olaslab.psykologen.platform.json;

/** Texten är inte giltig JSON. Säger var felet är. */
public final class JsonParseException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final String description;
    private final long line;
    private final long column;
    private final long offset;
    private final boolean bytes;

    JsonParseException(String description, long line, long column, long offset, boolean bytes) {
        super(
                "line "
                        + line
                        + ", column "
                        + column
                        + " ("
                        + (bytes ? "byte" : "char")
                        + " offset "
                        + offset
                        + "): "
                        + description);
        this.description = description;
        this.line = line;
        this.column = column;
        this.offset = offset;
        this.bytes = bytes;
    }

    public String description() {
        return description;
    }

    public long line() {
        return line;
    }

    public long column() {
        return column;
    }
}
