package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.json.JsonLimits;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Bygger en {@link Router}. Fel i vägarna samlas och kastas tillsammans av {@link #build()}. */
public final class RouterBuilder {
    private final List<Filter> filters = new ArrayList<>();
    private final List<Registration> registrations = new ArrayList<>();

    RouterBuilder() {}

    public RouterBuilder get(String path, WebHandler handler) {
        return route("GET", path, handler);
    }

    public RouterBuilder post(String path, WebHandler handler) {
        return route("POST", path, handler);
    }

    public RouterBuilder put(String path, WebHandler handler) {
        return route("PUT", path, handler);
    }

    private RouterBuilder route(String method, String path, WebHandler handler) {
        registrations.add(
                new Registration(
                        method,
                        Objects.requireNonNull(path, "path"),
                        Objects.requireNonNull(handler, "handler")));
        return this;
    }

    /** Filtren körs i den ordning de läggs till, också för vägar som inte finns. */
    public RouterBuilder filter(Filter filter) {
        filters.add(Objects.requireNonNull(filter, "filter"));
        return this;
    }

    public Router build() {
        List<String> problems = new ArrayList<>();
        Map<String, Map<String, WebHandler>> routes = new HashMap<>();
        for (Registration route : registrations) {
            String name = route.method() + " " + Text.quote(route.path());
            // En väg jämförs med begärans avkodade sökväg, så den måste själv vara en giltig
            // sökväg.
            if (!(Decoding.checkPath(route.path()) instanceof Decoding.ValidPath valid)
                    || !valid.decoded().equals(route.path())) {
                problems.add(name + ": not a plain path");
            } else if (routes.computeIfAbsent(route.path(), path -> new TreeMap<>())
                            .putIfAbsent(route.method(), route.handler())
                    != null) {
                problems.add(name + ": registered twice");
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(
                    "invalid routes:\n  - " + String.join("\n  - ", problems));
        }
        return new Router(
                routes,
                List.copyOf(filters),
                JsonLimits.DEFAULT,
                System.getLogger("se.olaslab.psykologen.platform.web"));
    }

    private record Registration(String method, String path, WebHandler handler) {}
}
