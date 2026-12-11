package de.bochmann.haushaltsbuch.vertraege.berechnung.kosten;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.geld;
import static org.assertj.core.api.Assertions.assertThat;

class EinmalkostenTests {

	private final List<Einmalkosten> eintraege = List.of(
			new Einmalkosten(LocalDate.of(2025, 12, 31), geld("49.00")),
			new Einmalkosten(LocalDate.of(2026, 1, 1), geld("99.99")),
			new Einmalkosten(LocalDate.of(2026, 12, 31), geld("0.01")));

	@Test
	void summeAllerEintraege() {
		assertThat(Einmalkosten.summe(eintraege)).isEqualTo(geld("149.00"));
		assertThat(Einmalkosten.summe(List.of())).isEqualTo(geld("0.00"));
	}

	@Test
	void imJahrNurDieDortFaelligen() {
		assertThat(Einmalkosten.summe(Einmalkosten.imJahr(eintraege, 2026))).isEqualTo(geld("100.00"));
		assertThat(Einmalkosten.imJahr(eintraege, 2027)).isEmpty();
	}

}
