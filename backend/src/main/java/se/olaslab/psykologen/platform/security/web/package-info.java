/**
 * Åtkomstregler, inloggning i sessionen och CSRF-skydd för routern.
 *
 * <p>{@link WebSecurity} är ett filter som ska ligga först av säkerhetsfiltren. Reglerna prövas i
 * ordning och ett anrop som ingen regel släpper igenom nekas. {@link Csrf} jämför cookien {@code
 * XSRF-TOKEN} med huvudet {@code X-XSRF-TOKEN}, som Angular skickar.
 */
package se.olaslab.psykologen.platform.security.web;
