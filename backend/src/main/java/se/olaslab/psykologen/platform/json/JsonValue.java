package se.olaslab.psykologen.platform.json;

/** Ett JSON-värde. */
public sealed interface JsonValue
        permits JsonObject, JsonArray, JsonString, JsonNumber, JsonBoolean, JsonNull {}
