package se.olaslab.psykologen.platform.http;

/** Svarar på ett anrop. */
@FunctionalInterface
public interface Handler {
    Response handle(Request http) throws Exception;
}
