package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokens;
import org.jspecify.annotations.Nullable;

import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;

/**
 * Keycloak-Sitzung eines angemeldeten Nutzers, gespeichert in der HTTP-Session: die aktuellen Tokens und wann die
 * Sitzung spätestens endet (*SSO Session Max*, lässt sich nicht verlängern).
 *
 * @param ende Beginn der Sitzung plus {@code ssoSessionMaxLifespan} des Realms ({@link KeycloakRealm})
 */
record KeycloakSitzung(KeycloakTokens tokens, Instant ende) implements Serializable {

	static final String ATTRIBUT = KeycloakSitzung.class.getName();

	/** Etwas vor dem Ablauf erneuern, damit das Token während eines Requests nicht abläuft. */
	private static final Duration VORLAUF = Duration.ofSeconds(30);

	String refreshToken() {
		return tokens.refreshToken();
	}

	boolean mussErneuertWerden(Instant jetzt) {
		return jetzt.plus(VORLAUF).isAfter(tokens.accessTokenAblauf());
	}

	/** Dieselbe Sitzung mit erneuerten Tokens; das Ende bleibt. */
	KeycloakSitzung mit(KeycloakTokens neu) {
		return new KeycloakSitzung(neu, ende);
	}

	/**
	 * Zeit bis zum Ablauf wegen Inaktivität: das Kürzere aus Session-Timeout des Backends (beginnt mit jedem Request
	 * neu) und Restzeit des Refresh Tokens (beginnt nur mit einer Erneuerung neu), nie mehr als bis zum Ende.
	 *
	 * @param sessionTimeout Timeout der HTTP-Session; {@code null}, wenn sie nicht von selbst abläuft
	 */
	Duration restBisInaktiv(Instant jetzt, @Nullable Duration sessionTimeout) {
		Duration rest = restBisEnde(jetzt);
		if (sessionTimeout != null && sessionTimeout.compareTo(rest) < 0) {
			rest = sessionTimeout;
		}
		Instant refreshTokenAblauf = tokens.refreshTokenAblauf();
		if (refreshTokenAblauf != null && refreshTokenAblauf.isBefore(jetzt.plus(rest))) {
			rest = nichtNegativ(Duration.between(jetzt, refreshTokenAblauf));
		}
		return rest;
	}

	/** Zeit bis zum festen Ende der Sitzung (*SSO Session Max*), nie negativ. */
	Duration restBisEnde(Instant jetzt) {
		return nichtNegativ(Duration.between(jetzt, ende));
	}

	private static Duration nichtNegativ(Duration dauer) {
		return dauer.isNegative() ? Duration.ZERO : dauer;
	}

}
