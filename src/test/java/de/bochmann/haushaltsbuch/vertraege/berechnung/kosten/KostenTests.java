package de.bochmann.haushaltsbuch.vertraege.berechnung.kosten;

import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import org.junit.jupiter.api.Test;

import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.geld;
import static org.assertj.core.api.Assertions.assertThat;

class KostenTests {

	@Test
	void proJahrExakt() {
		assertThat(Kosten.proJahr(geld("19.99"), Zahlweise.MONATLICH)).isEqualTo(geld("239.88"));
		assertThat(Kosten.proJahr(geld("18.75"), Zahlweise.VIERTELJAEHRLICH)).isEqualTo(geld("75.00"));
		assertThat(Kosten.proJahr(geld("60.00"), Zahlweise.HALBJAEHRLICH)).isEqualTo(geld("120.00"));
		assertThat(Kosten.proJahr(geld("586.80"), Zahlweise.JAEHRLICH)).isEqualTo(geld("586.80"));
	}

	@Test
	void proMonatAusDemJahrGerundet() {
		assertThat(Kosten.proMonat(geld("586.80"), Zahlweise.JAEHRLICH, 2)).isEqualTo(geld("48.90"));
		assertThat(Kosten.proMonat(geld("55.08"), Zahlweise.VIERTELJAEHRLICH, 2)).isEqualTo(geld("18.36"));
		assertThat(Kosten.proMonat(geld("10.00"), Zahlweise.VIERTELJAEHRLICH, 2)).isEqualTo(geld("3.33"));
		assertThat(Kosten.proMonat(geld("19.99"), Zahlweise.MONATLICH, 2)).isEqualTo(geld("19.99"));
	}

}
