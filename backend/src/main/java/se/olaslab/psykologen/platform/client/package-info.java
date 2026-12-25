/**
 * HTTP-klient för andra tjänsters JSON-API:er, ovanpå {@link java.net.http.HttpClient}.
 *
 * <p>{@link RestClient} bygger och skickar anropen. Ett svar utanför 2xx blir ett {@link
 * RestClientResponseException} och ett anrop som inte kom fram ett {@link
 * RestClientTransportException}. Felens texter döljer hemligheter ur anropets huvuden, så att en
 * API-nyckel inte hamnar i loggen. {@link Retry} försöker igen vid tillfälliga fel.
 */
package se.olaslab.psykologen.platform.client;
