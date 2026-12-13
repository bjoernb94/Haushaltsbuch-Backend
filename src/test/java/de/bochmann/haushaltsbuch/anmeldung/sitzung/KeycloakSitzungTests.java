package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokens;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakSitzungTests {

	private static final Instant JETZT = Instant.parse("2026-12-06T10:00:00Z");

	private static final Duration SESSION_TIMEOUT = Duration.ofMinutes(30);

	@Test
	void sessionTimeoutWennRefreshTokenLaengerHaelt() {
		var sitzung = sitzung(JETZT.plusSeconds(1800 + 60), JETZT.plus(Duration.ofHours(10)));

		assertThat(sitzung.restBisInaktiv(JETZT, SESSION_TIMEOUT)).isEqualTo(SESSION_TIMEOUT);
		assertThat(sitzung.restBisEnde(JETZT)).isEqualTo(Duration.ofHours(10));
	}

	/** Das Refresh Token beginnt nur mit einer Erneuerung neu, also höchstens alle 5 Minuten. */
	@Test
	void refreshTokenWennEsFrueherAblaeuft() {
		var sitzung = sitzung(JETZT.plusSeconds(1500), JETZT.plus(Duration.ofHours(10)));

		assertThat(sitzung.restBisInaktiv(JETZT, SESSION_TIMEOUT)).isEqualTo(Duration.ofSeconds(1500));
	}

	@Test
	void nieLaengerAlsBisZumEnde() {
		var sitzung = sitzung(JETZT.plusSeconds(1800), JETZT.plusSeconds(600));

		assertThat(sitzung.restBisInaktiv(JETZT, SESSION_TIMEOUT)).isEqualTo(Duration.ofSeconds(600));
	}

	@Test
	void ohneAblaufDesRefreshTokensUndOhneSessionTimeoutBisZumEnde() {
		var sitzung = sitzung(null, JETZT.plusSeconds(600));

		assertThat(sitzung.restBisInaktiv(JETZT, null)).isEqualTo(Duration.ofSeconds(600));
	}

	@Test
	void abgelaufenIstNull() {
		var sitzung = sitzung(JETZT.minusSeconds(5), JETZT.minusSeconds(1));

		assertThat(sitzung.restBisInaktiv(JETZT, SESSION_TIMEOUT)).isZero();
		assertThat(sitzung.restBisEnde(JETZT)).isZero();
	}

	@Test
	void erneuerteTokensBehaltenDasEnde() {
		var sitzung = sitzung(JETZT.plusSeconds(60), JETZT.plusSeconds(3600));

		var erneuert = sitzung.mit(new KeycloakTokens("rt-neu", JETZT.plusSeconds(300), JETZT.plusSeconds(1800)));

		assertThat(erneuert.ende()).isEqualTo(JETZT.plusSeconds(3600));
		assertThat(erneuert.refreshToken()).isEqualTo("rt-neu");
	}

	private static KeycloakSitzung sitzung(Instant refreshTokenAblauf, Instant ende) {
		return new KeycloakSitzung(new KeycloakTokens("rt", JETZT.plusSeconds(300), refreshTokenAblauf), ende);
	}

}
