package se.olaslab.psykologen.storage;

import static se.olaslab.psykologen.platform.json.codec.JsonCodec.field;
import static se.olaslab.psykologen.platform.json.codec.JsonCodecs.DOUBLE;
import static se.olaslab.psykologen.platform.json.codec.JsonCodecs.LONG;
import static se.olaslab.psykologen.platform.json.codec.JsonCodecs.STRING;
import static se.olaslab.psykologen.platform.json.codec.JsonCodecs.nullable;

import se.olaslab.psykologen.platform.json.codec.JsonCodec;

public record HistoryEntry(String type, long timestamp, double elapsedMinutes, String change) {

    public static final String PROFILE = "profile";
    public static final String PLAN = "plan";
    public static final String THOUGHTS = "thoughts";
    public static final String THREADS = "threads";

    public static final JsonCodec<HistoryEntry> CODEC = JsonCodec.object(HistoryEntry::new,
            field("type", STRING, HistoryEntry::type),
            field("timestamp", LONG, HistoryEntry::timestamp),
            field("elapsedMinutes", DOUBLE, HistoryEntry::elapsedMinutes),
            field("change", nullable(STRING), HistoryEntry::change));

    public static HistoryEntry now(String type, double elapsedMinutes, String change) {
        return new HistoryEntry(type, System.currentTimeMillis(), elapsedMinutes, change);
    }
}
