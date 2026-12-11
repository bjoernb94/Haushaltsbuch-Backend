package de.bochmann.haushaltsbuch.shared.wechselkurse;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.cache.concurrent.ConcurrentMapCache;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class WechselkurseHealthIndicatorTests {

	private final VerstellbareUhr uhr = new VerstellbareUhr("2026-12-09T12:00");

	private final KursquelleAttrappe ezb = new KursquelleAttrappe().kurs("USD", "2026-12-08", "1.10");

	private final Wechselkurse wechselkurse = new Wechselkurse(ezb, new ConcurrentMapCache("test"), uhr,
			new Veroeffentlichung(LocalTime.of(16, 0)), Duration.ofMinutes(30), Duration.ofMinutes(5));

	private final WechselkurseHealthIndicator indicator = new WechselkurseHealthIndicator(wechselkurse);

	private void abfragen() {
		wechselkurse.kurs(Waehrung.EUR, Waehrung.USD, LocalDate.parse("2026-12-08"));
	}

	@Test
	void unbekanntVorDerErstenAbfrage() {
		Health health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.UNKNOWN);
		assertThat(health.getDetails()).isEmpty();
		assertThat(ezb.anfragen).isEmpty();
	}

	@Test
	void upNachErfolgreichemAbruf() {
		abfragen();

		Health health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.UP);
		assertThat(health.getDetails())
				.containsEntry("letzterErfolg", "2026-12-09T11:00:00Z")
				.containsEntry("neuesterKurs", "2026-12-08")
				.doesNotContainKey("letzterFehler");
	}

	@Test
	void downNachFehlgeschlagenemAbrufMitAltemStand() {
		abfragen();
		ezb.faellt = true;
		uhr.stellen("2026-12-09T16:00");
		abfragen();

		Health health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.DOWN);
		assertThat(health.getDetails())
				.containsEntry("letzterErfolg", "2026-12-09T11:00:00Z")
				.containsEntry("letzterFehler", "2026-12-09T15:00:00Z")
				.containsEntry("neuesterKurs", "2026-12-08");
	}

	@Test
	void wiederUpNachErneutemErfolg() {
		ezb.faellt = true;
		abfragen();
		assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);

		ezb.faellt = false;
		uhr.stellen("2026-12-09T12:05");
		abfragen();

		assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
	}

}
