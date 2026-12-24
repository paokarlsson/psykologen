package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Response;
import se.olaslab.psykologen.platform.json.Json;
import se.olaslab.psykologen.platform.json.JsonArray;
import se.olaslab.psykologen.platform.json.JsonObject;
import se.olaslab.psykologen.platform.json.JsonObject.Builder;
import se.olaslab.psykologen.platform.json.JsonString;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Ett felsvar enligt RFC 9457. */
public record Problem(
        String type,
        String title,
        int status,
        Optional<String> detail,
        Optional<String> instance,
        JsonObject extensions) {
    public static final String MEDIA_TYPE = "application/problem+json";
    public static final int MAX_TEXT = 2000;
    public static final int MAX_ERRORS = 100;
    private static final Set<String> STANDARD_MEMBERS =
            Set.of("type", "title", "status", "detail", "instance");

    public Problem(
            String type,
            String title,
            int status,
            Optional<String> detail,
            Optional<String> instance,
            JsonObject extensions) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(instance, "instance");
        Objects.requireNonNull(extensions, "extensions");
        checkStatus(status);
        if (type.isEmpty()) {
            throw new IllegalArgumentException(
                    "the problem type must not be empty (use about:blank)");
        }

        for (String name : extensions.members().keySet()) {
            if (STANDARD_MEMBERS.contains(name)) {
                throw new IllegalArgumentException(
                        "extension member " + Text.quote(name) + " is a standard member");
            }
        }

        type = Text.truncate(type, MAX_TEXT);
        title = Text.truncate(title, MAX_TEXT);
        detail = detail.map(text -> Text.truncate(text, MAX_TEXT));
        instance = instance.map(text -> Text.truncate(text, MAX_TEXT));
        extensions = (JsonObject) cut(extensions);
        this.type = type;
        this.title = title;
        this.status = status;
        this.detail = detail;
        this.instance = instance;
        this.extensions = extensions;
    }

    public static Problem of(int status) {
        return new Problem(
                "about:blank",
                standardTitle(status),
                status,
                Optional.empty(),
                Optional.empty(),
                JsonObject.of());
    }

    public Problem withTitle(String title) {
        return new Problem(type, title, status, detail, instance, extensions);
    }

    public Problem withDetail(String detail) {
        return new Problem(type, title, status, Optional.of(detail), instance, extensions);
    }

    public Problem withInstance(String instance) {
        return new Problem(type, title, status, detail, Optional.of(instance), extensions);
    }

    public Problem withExtension(String name, JsonValue value) {
        Builder builder = JsonObject.builder();
        extensions.members().forEach(builder::put);
        builder.put(name, value);
        return new Problem(type, title, status, detail, instance, builder.build());
    }

    public Problem withErrors(List<FieldError> errors) {
        List<JsonValue> values = new ArrayList<>(Math.min(errors.size(), MAX_ERRORS));

        for (FieldError error : errors) {
            if (values.size() == MAX_ERRORS) {
                break;
            }

            values.add(error.toJson());
        }

        return withExtension("errors", JsonArray.copyOf(values));
    }

    public JsonObject toJson() {
        Builder put =
                JsonObject.builder().put("type", type).put("title", title).put("status", status);
        detail.ifPresent(value -> put.put("detail", value));
        instance.ifPresent(text -> put.put("instance", text));
        extensions.members().forEach(put::put);
        return put.build();
    }

    public Response toResponse() {
        return Response.bytes(
                status, MEDIA_TYPE, Json.write(toJson()).getBytes(StandardCharsets.UTF_8));
    }

    private static JsonValue cut(JsonValue value) {
        return (switch (value) {
            case JsonString jsonString ->
                    jsonString.value().length() > MAX_TEXT
                            ? JsonString.of(Text.truncate(jsonString.value(), MAX_TEXT))
                            : jsonString;
            case JsonArray array -> {
                List<JsonValue> values = new ArrayList<>(array.values().size());
                boolean changed = false;

                for (JsonValue element : array.values()) {
                    JsonValue shortened = cut(element);
                    changed |= shortened != element;
                    values.add(shortened);
                }

                yield changed ? JsonArray.copyOf(values) : array;
            }
            case JsonObject object -> {
                Builder builder = JsonObject.builder();
                boolean changed = false;

                for (var entry : object.members().entrySet()) {
                    JsonValue shortened = cut(entry.getValue());
                    changed |= shortened != entry.getValue();
                    builder.put(entry.getKey(), shortened);
                }

                yield changed ? builder.build() : object;
            }
            default -> value;
        });
    }

    static void checkStatus(int status) {
        if (status < 400 || status > 599) {
            throw new IllegalArgumentException(
                    "a problem status must be between 400 and 599, was " + status);
        }
    }

    static String standardTitle(int status) {
        return switch (status) {
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 402 -> "Payment Required";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 406 -> "Not Acceptable";
            case 407 -> "Proxy Authentication Required";
            case 408 -> "Request Timeout";
            case 409 -> "Conflict";
            case 410 -> "Gone";
            case 411 -> "Length Required";
            case 412 -> "Precondition Failed";
            case 413 -> "Content Too Large";
            case 414 -> "URI Too Long";
            case 415 -> "Unsupported Media Type";
            case 416 -> "Range Not Satisfiable";
            case 417 -> "Expectation Failed";
            default -> status >= 500 ? "Server Error" : "Client Error";
            case 421 -> "Misdirected Request";
            case 422 -> "Unprocessable Content";
            case 426 -> "Upgrade Required";
            case 428 -> "Precondition Required";
            case 429 -> "Too Many Requests";
            case 431 -> "Request Header Fields Too Large";
            case 451 -> "Unavailable For Legal Reasons";
            case 500 -> "Internal Server Error";
            case 501 -> "Not Implemented";
            case 502 -> "Bad Gateway";
            case 503 -> "Service Unavailable";
            case 504 -> "Gateway Timeout";
            case 505 -> "HTTP Version Not Supported";
        };
    }

    public record FieldError(String path, String message) {
        JsonObject toJson() {
            return JsonObject.builder().put("path", path).put("message", message).build();
        }
    }
}
