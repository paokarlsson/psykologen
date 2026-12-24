package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Headers;
import se.olaslab.psykologen.platform.http.Headers.Field;
import se.olaslab.psykologen.platform.http.Response;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Ett undantag som blir ett felsvar. */
public class WebException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int status;
    private final String title;
    private final String detail;
    private final transient Headers headers;
    private final transient List<Problem.FieldError> errors;

    public WebException(int status) {
        this(status, null, null, Headers.EMPTY);
    }

    public WebException(int status, String detail) {
        this(status, null, Objects.requireNonNull(detail, "detail"), Headers.EMPTY);
    }

    public WebException(int status, String title, String detail) {
        this(status, Objects.requireNonNull(title, "title"), detail, Headers.EMPTY);
    }

    protected WebException(int status, String title, String detail, Headers headers) {
        this(status, title, detail, headers, List.of());
    }

    protected WebException(
            int status,
            String text,
            String detail,
            Headers headers,
            List<Problem.FieldError> errors) {
        Problem.checkStatus(status);
        Objects.requireNonNull(headers, "headers");
        Objects.requireNonNull(errors, "errors");
        String title = text == null ? Problem.standardTitle(status) : text;
        super(status + " " + title + (detail == null ? "" : ": " + detail));
        this.status = status;
        this.title = title;
        this.detail = detail;
        this.headers = headers;
        this.errors = List.copyOf(errors);
    }

    public int status() {
        return status;
    }

    public String title() {
        return title;
    }

    public Optional<String> detail() {
        return Optional.ofNullable(detail);
    }

    public Problem problem(String instance) {
        Problem title = Problem.of(status).withTitle(this.title);
        if (detail != null) {
            title = title.withDetail(detail);
        }

        if (!errors.isEmpty()) {
            title = title.withErrors(errors);
        }

        return instance == null ? title : title.withInstance(instance);
    }

    public Response toResponse(WebRequest webRequest) {
        Response response = problem(webRequest.path()).toResponse();

        for (Field field : headers.fields()) {
            response = response.withHeader(field.name(), field.value());
        }

        return response;
    }
}
