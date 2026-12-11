package de.bochmann.haushaltsbuch.shared.geld;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WaehrungswechselTests {

	@Test
	void passtBeiEinemWechselAnDieStellenAn() {
		var wechsel = new Waehrungswechsel(Waehrung.EUR, Waehrung.ISK);

		assertThat(wechsel.gewechselt()).isTrue();
		assertThat(wechsel.angepasst(new BigDecimal("12.50"))).isEqualTo(new BigDecimal("13.00"));
		assertThat(wechsel.angepasst(new BigDecimal("12.00"))).isEqualTo(new BigDecimal("12.00"));
		assertThat(wechsel.angepasst(null)).isNull();
	}

	/** Ohne Wechsel bleibt alles, wie es ist; zu viele Stellen meldet dann die Regel {@link Nachkommastellen}. */
	@Test
	void ohneWechselUnveraendert() {
		assertThat(new Waehrungswechsel(Waehrung.ISK, Waehrung.ISK).angepasst(new BigDecimal("12.50")))
				.isEqualTo(new BigDecimal("12.50"));
		assertThat(new Waehrungswechsel(null, Waehrung.ISK).gewechselt()).isFalse();
		assertThat(new Waehrungswechsel(null, Waehrung.ISK).angepasst(new BigDecimal("12.50")))
				.isEqualTo(new BigDecimal("12.50"));
	}

	/** In eine Währung mit mehr Stellen passt jeder Betrag. */
	@Test
	void mehrStellenAendernNichts() {
		assertThat(new Waehrungswechsel(Waehrung.ISK, Waehrung.EUR).angepasst(new BigDecimal("1250.00")))
				.isEqualTo(new BigDecimal("1250.00"));
	}

	@Test
	void nachkommastellen() {
		List<Verstoss> verstoesse = new ArrayList<>();

		Nachkommastellen.pruefe("betrag", new BigDecimal("12.00"), Waehrung.ISK, verstoesse);
		Nachkommastellen.pruefe("betrag", null, Waehrung.ISK, verstoesse);
		Nachkommastellen.pruefe("betrag", new BigDecimal("12.50"), Waehrung.EUR, verstoesse);
		assertThat(verstoesse).isEmpty();

		Nachkommastellen.pruefe("preise[1].betrag", new BigDecimal("12.50"), Waehrung.ISK, verstoesse);
		assertThat(verstoesse).containsExactly(new Verstoss("preise[1].betrag", "Nachkommastellen", Map.of("stellen", 0)));
	}

}
