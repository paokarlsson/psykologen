/**
 * Router, filter, sessioner, cookies och felsvar ovanpå {@code platform.http}.
 *
 * <p>{@link Router} skickar anropet genom filtren till en {@link WebHandler}. Ett undantag blir ett
 * felsvar enligt RFC 9457 ({@link Problem}). {@link Sessions} håller sessionerna i minnet, och
 * {@link ForwardedHeaders} tar över klientens adress och schema från en betrodd proxy.
 */
package se.olaslab.psykologen.platform.web;
