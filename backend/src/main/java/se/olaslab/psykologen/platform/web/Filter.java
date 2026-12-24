package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Response;

/** Ett steg före och efter hanteraren. */
@FunctionalInterface
public interface Filter {
    Response filter(WebRequest request, Chain chain) throws Exception;

    @FunctionalInterface
    public interface Chain {
        Response proceed(WebRequest request) throws Exception;
    }
}
