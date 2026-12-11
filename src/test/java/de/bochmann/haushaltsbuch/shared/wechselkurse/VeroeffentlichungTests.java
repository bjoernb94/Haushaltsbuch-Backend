package de.bochmann.haushaltsbuch.shared.wechselkurse;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class VeroeffentlichungTests {

	private final Veroeffentlichung veroeffentlichung = new Veroeffentlichung(LocalTime.of(16, 0));

	private static final YearMonth DEZEMBER = YearMonth.of(2026, 12);

	private String letzte(YearMonth monat, String jetzt) {
		return veroeffentlichung.letzte(monat, LocalDateTime.parse(jetzt)).map(LocalDateTime::toString).orElse(null);
	}

	@Test
	void abDerUhrzeitHeute() {
		assertThat(letzte(DEZEMBER, "2026-12-09T15:59")).isEqualTo("2026-12-08T16:00");
		assertThat(letzte(DEZEMBER, "2026-12-09T16:00")).isEqualTo("2026-12-09T16:00");
	}

	@Test
	void amWochenendeDerFreitag() {
		assertThat(letzte(DEZEMBER, "2026-12-13T18:00")).isEqualTo("2026-12-11T16:00");
		assertThat(letzte(DEZEMBER, "2026-12-14T09:00")).isEqualTo("2026-12-11T16:00");
	}

	@Test
	void fuerAbgeschlosseneMonateDerLetzteWerktag() {
		assertThat(letzte(YearMonth.of(2026, 10), "2026-12-09T12:00")).isEqualTo("2026-10-30T16:00");
	}

	@Test
	void keineVorDerErstenImMonat() {
		// 1. Dezember 2026 ist ein Dienstag.
		assertThat(letzte(DEZEMBER, "2026-12-01T10:00")).isNull();
		assertThat(letzte(YearMonth.of(2027, 1), "2026-12-09T12:00")).isNull();
	}

}
