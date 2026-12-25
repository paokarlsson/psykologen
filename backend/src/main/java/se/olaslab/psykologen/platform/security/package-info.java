/**
 * Lösenord och inloggning, oberoende av HTTP.
 *
 * <p>{@link Authenticator} prövar användarnamn och lösenord och tar lika lång tid för ett okänt
 * namn som för ett fel lösenord. {@link PasswordHasher} hashar med BCrypt i samma format som Spring
 * Security ({@code {bcrypt}$2a$...}), så äldre hashar fungerar.
 */
package se.olaslab.psykologen.platform.security;
