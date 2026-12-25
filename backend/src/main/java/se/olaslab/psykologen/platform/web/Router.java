package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Handler;
import se.olaslab.psykologen.platform.http.Headers;
import se.olaslab.psykologen.platform.http.LoggedThrowable;
import se.olaslab.psykologen.platform.http.Request;
import se.olaslab.psykologen.platform.http.RequestBodyException;
import se.olaslab.psykologen.platform.http.Response;
import se.olaslab.psykologen.platform.json.JsonLimits;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Hittar hanteraren för väg och metod, och kör den genom filtren. */
public final class Router implements Handler {
    /** Metod och hanterare per väg. */
    private final Map<String, Map<String, WebHandler>> routes;

    private final List<Filter> filters;
    private final JsonLimits jsonLimits;
    private final Logger log;

    Router(
            Map<String, Map<String, WebHandler>> routes,
            List<Filter> filters,
            JsonLimits jsonLimits,
            Logger log) {
        this.routes = routes;
        this.filters = filters;
        this.jsonLimits = jsonLimits;
        this.log = log;
    }

    public static RouterBuilder builder() {
        return new RouterBuilder();
    }

    /** Kör filtren och sedan hanteraren. Filtren körs även när svaret blir 400, 404 eller 405. */
    @Override
    public Response handle(Request http) throws Exception {
        if (http.path().equals("*")) {
            return run(
                    new WebRequest(http, "*", jsonLimits),
                    request -> {
                        throw new WebException(
                                404,
                                "Not Found",
                                "The asterisk-form request-target (OPTIONS *) is not routed.");
                    });
        }
        return switch (Decoding.checkPath(http.path())) {
            case Decoding.InvalidPath invalid ->
                    run(
                            new WebRequest(http, http.path(), jsonLimits),
                            request -> {
                                throw new WebException(
                                        400,
                                        "Bad Request",
                                        "Invalid request path: " + invalid.reason() + ".");
                            });
            case Decoding.ValidPath valid ->
                    run(
                            new WebRequest(http, valid.decoded(), jsonLimits),
                            handler(http.method(), valid.decoded()));
        };
    }

    private WebHandler handler(String method, String path) {
        Map<String, WebHandler> methods = routes.get(path);
        if (methods == null) {
            return request -> {
                throw new WebException(404);
            };
        }
        WebHandler handler = methods.get(method);
        if (handler == null && method.equals("HEAD")) {
            handler = methods.get("GET");
        }
        if (handler != null) {
            return handler;
        }
        String allowed = allowed(methods.keySet());
        if (method.equals("OPTIONS")) {
            return request -> Response.status(204).withHeader("Allow", allowed);
        }
        return request -> {
            throw new MethodNotAllowed(allowed);
        };
    }

    private static String allowed(Set<String> methods) {
        Set<String> allowed = new TreeSet<>(methods);
        if (allowed.contains("GET")) {
            allowed.add("HEAD");
        }
        allowed.add("OPTIONS");
        return String.join(", ", allowed);
    }

    private Response run(WebRequest request, WebHandler handler) throws Exception {
        return new Step(0, handler).proceed(request);
    }

    private Response failed(Exception e, WebRequest webRequest) throws Exception {
        if (e instanceof WebException webException) {
            try {
                return webException.toResponse(webRequest);
            } catch (Exception failure) {
                log.log(
                        Level.ERROR,
                        webRequest
                                + ": the response of "
                                + LoggedThrowable.describe(e)
                                + " failed; answering 500",
                        LoggedThrowable.of(failure));
                return internalError(webRequest);
            }
        }

        if (isBodyFailure(e)) {
            throw e;
        }

        log.log(Level.ERROR, webRequest + " failed; answering 500", LoggedThrowable.of(e));
        return internalError(webRequest);
    }

    private static boolean isBodyFailure(Throwable e) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Throwable cause = e; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof RequestBodyException) {
                return true;
            }
        }

        return false;
    }

    private static Response internalError(WebRequest webRequest) {
        return Problem.of(500).withInstance(webRequest.path()).toResponse();
    }

    @Override
    public String toString() {
        return "Router[" + routes.size() + " paths, " + filters.size() + " filters]";
    }

    private static final class MethodNotAllowed extends WebException {
        private static final long serialVersionUID = 1L;

        MethodNotAllowed(String allowed) {
            super(405, null, "Allowed methods: " + allowed + ".", Headers.of("Allow", allowed));
        }
    }

    /** Ett steg i filterkedjan. Ett undantag blir ett svar i steget där det kastas. */
    private final class Step implements Filter.Chain {
        private final int index;
        private final WebHandler handler;

        Step(int index, WebHandler handler) {
            this.index = index;
            this.handler = handler;
        }

        @Override
        public Response proceed(WebRequest request) throws Exception {
            Objects.requireNonNull(request, "a filter passed a null request to next.proceed");
            try {
                if (index < filters.size()) {
                    return Objects.requireNonNull(
                            filters.get(index).filter(request, new Step(index + 1, handler)),
                            "the filter returned null");
                }
                return Objects.requireNonNull(handler.handle(request), "the handler returned null");
            } catch (Exception e) {
                return failed(e, request);
            }
        }
    }
}
