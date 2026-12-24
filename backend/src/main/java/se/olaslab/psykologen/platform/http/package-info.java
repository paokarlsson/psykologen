/**
 * HTTP/1.1-server på virtuella trådar.
 *
 * <p>{@link HttpServer} tar emot anslutningar och lämnar varje anrop till en {@link Handler}.
 * Tolkningen av anrop är strikt enligt RFC 9110 och RFC 9112, och storlekar och tider begränsas av
 * {@link HttpLimits} och {@link HttpTimeouts}. TLS sköts av Caddy framför appen.
 */
package se.olaslab.psykologen.platform.http;
