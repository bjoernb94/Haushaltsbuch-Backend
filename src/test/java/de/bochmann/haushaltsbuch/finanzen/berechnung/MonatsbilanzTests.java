package de.bochmann.haushaltsbuch.finanzen.berechnung;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Was in einem Monat gebucht ist (KO-8). */
class MonatsbilanzTests {

	private static final YearMonth NOVEMBER = YearMonth.parse("2026-11");

	/** Aus Auszügen und von Hand, nur der Monat; Ausgaben als positiver Betrag. */
	@Test
	void bilanzDesMonats() {
		var buchungen = List.of(
				new Kontobuchung(LocalDate.parse("2026-10-31"), new BigDecimal("-5.00"), Buchungsherkunft.IMPORT),
				new Kontobuchung(LocalDate.parse("2026-11-01"), new BigDecimal("2500.00"), Buchungsherkunft.IMPORT),
				new Kontobuchung(LocalDate.parse("2026-11-15"), new BigDecimal("-42.50"), Buchungsherkunft.IMPORT),
				new Kontobuchung(LocalDate.parse("2026-11-30"), new BigDecimal("-7.50"), Buchungsherkunft.VON_HAND),
				new Kontobuchung(LocalDate.parse("2026-12-01"), new BigDecimal("100.00"), Buchungsherkunft.IMPORT));

		Monatsbilanz bilanz = Monatsbilanz.aus(buchungen, NOVEMBER);

		assertThat(bilanz).isEqualTo(new Monatsbilanz(NOVEMBER, new BigDecimal("2500.00"), new BigDecimal("50.00")));
		assertThat(bilanz.veraenderung()).isEqualByComparingTo("2450.00");
	}

	@Test
	void ohneBuchungenNull() {
		assertThat(Monatsbilanz.aus(List.of(), NOVEMBER))
				.isEqualTo(new Monatsbilanz(NOVEMBER, new BigDecimal("0.00"), new BigDecimal("0.00")));
	}

}
