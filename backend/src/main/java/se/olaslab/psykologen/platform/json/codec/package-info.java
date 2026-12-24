/**
 * Översätter mellan JSON och appens egna typer.
 *
 * <p>En {@link JsonCodec} byggs av {@link JsonCodecs} och {@link Field} i vanlig kod, utan
 * annoteringar eller reflektion. Läsningen samlar alla fel i en {@link JsonMappingException}, var
 * och en med sin väg.
 */
package se.olaslab.psykologen.platform.json.codec;
