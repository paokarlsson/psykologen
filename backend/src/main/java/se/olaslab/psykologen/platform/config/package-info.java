/**
 * Konfiguration ur flera källor: standardvärden, {@code .env}, miljövariabler och argument.
 *
 * <p>{@link Config} slår ihop källorna, där en senare vinner över en tidigare. Alla fel samlas och
 * visas på en gång i {@link ConfigException}, och känsliga värden skrivs aldrig ut.
 */
package se.olaslab.psykologen.platform.config;
