package se.olaslab.psykologen.platform.web;

import se.olaslab.psykologen.platform.http.Response;

/** Svarar på ett anrop i routern. */
@FunctionalInterface
public interface WebHandler {
    Response handle(WebRequest webRequest) throws Exception;
}
