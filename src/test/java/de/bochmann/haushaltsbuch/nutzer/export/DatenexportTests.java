package de.bochmann.haushaltsbuch.nutzer.export;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatenexportTests {

	private static final Instant START = Instant.parse("2026-12-20T10:00:00Z");

	private final Datenexport export = new Datenexport(UUID.randomUUID(), START);

	@Test
	void dreiVersucheMitPausen() {
		assertThat(export.versuchBeginnen(START)).isTrue();
		export.fehlversuchVermerken(START);

		Instant zweiter = START.plus(Duration.ofMinutes(1));
		assertThat(export.versuchBeginnen(zweiter.minusMillis(1))).isFalse();
		assertThat(export.versuchBeginnen(zweiter)).isTrue();
		export.fehlversuchVermerken(zweiter);

		Instant dritter = zweiter.plus(Duration.ofMinutes(5));
		assertThat(export.versuchBeginnen(dritter.minusMillis(1))).isFalse();
		assertThat(export.versuchBeginnen(dritter)).isTrue();
		assertThat(export.getStatus()).isEqualTo(Exportstatus.OFFEN);
		export.fehlversuchVermerken(dritter);

		assertThat(export.getStatus()).isEqualTo(Exportstatus.FEHLGESCHLAGEN);
	}

	/** Nach einem Absturz fehlt der Vermerk; der Versuch zählt trotzdem. */
	@Test
	void abgestuerzteVersucheEndenAuch() {
		Instant jetzt = START;
		for (int versuch = 1; versuch <= Datenexport.VERSUCHE; versuch++) {
			assertThat(export.versuchBeginnen(jetzt)).isTrue();
			assertThat(export.versuchBeginnen(jetzt)).isFalse();
			jetzt = jetzt.plus(Duration.ofMinutes(5));
		}

		assertThat(export.versuchBeginnen(jetzt)).isFalse();
		assertThat(export.getStatus()).isEqualTo(Exportstatus.FEHLGESCHLAGEN);
	}

	@Test
	void sperreZaehltAbDemVersand() {
		Instant versand = START.plus(Duration.ofMinutes(6));
		export.versuchBeginnen(versand);
		export.versandVermerken(versand);

		assertThatThrownBy(() -> export.anfordern(versand.plus(Datenexport.SPERRE).minusMillis(1)))
				.isInstanceOf(ExportZuFruehException.class);
		assertThat(export.getStatus()).isEqualTo(Exportstatus.VERSENDET);

		Instant danach = versand.plus(Datenexport.SPERRE);
		export.anfordern(danach);
		assertThat(export.getStatus()).isEqualTo(Exportstatus.OFFEN);
		assertThat(export.getAngefordertAm()).isEqualTo(danach);
		assertThat(export.getVersuche()).isZero();
		assertThat(export.getVersendetAm()).isNull();
		assertThat(export.versuchBeginnen(danach)).isTrue();
	}

}
