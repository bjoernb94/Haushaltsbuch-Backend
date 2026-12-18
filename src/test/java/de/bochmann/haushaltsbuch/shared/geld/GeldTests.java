package de.bochmann.haushaltsbuch.shared.geld;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class GeldTests {

	@Test
	void ergaenztNachkommastellen() {
		assertThat(Geld.normiert(new BigDecimal("12.3"))).isEqualTo(new BigDecimal("12.30"));
		assertThat(Geld.normiert(new BigDecimal("12"))).isEqualTo(new BigDecimal("12.00"));
		assertThat(Geld.normiert(null)).isNull();
		assertThat(Geld.NULL).isEqualTo(new BigDecimal("0.00"));
	}

	@Test
	void rundetNichtStillschweigend() {
		// Mehr als zwei Nachkommastellen lehnt die Validierung ab (@Digits an den Wertfeldern).
		assertThat(Geld.normiert(new BigDecimal("12.345"))).isEqualTo(new BigDecimal("12.345"));
	}

	/** Für die Antwort genau mit den Stellen der Währung, ohne zu runden (ADR 0037). */
	@Test
	void fuerAusgabeMitDenStellenDerWaehrung() {
		assertThat(Geld.fuerAusgabe(new BigDecimal("12.5"), 2).toPlainString()).isEqualTo("12.50");
		assertThat(Geld.fuerAusgabe(new BigDecimal("12500.00"), 0).toPlainString()).isEqualTo("12500");
		assertThat(Geld.fuerAusgabe(new BigDecimal("1E+3"), 2).toPlainString()).isEqualTo("1000.00");
		assertThat(Geld.fuerAusgabe(new BigDecimal("12.345"), 2).toPlainString()).isEqualTo("12.345");
		assertThat(Geld.fuerAusgabe(null, 2)).isNull();
	}

	@Test
	void rundetKaufmaennisch() {
		assertThat(Geld.mal(new BigDecimal("10.00"), new BigDecimal("0.2345"), 2)).isEqualTo(new BigDecimal("2.35"));
		assertThat(Geld.mal(new BigDecimal("-10.00"), new BigDecimal("0.2345"), 2)).isEqualTo(new BigDecimal("-2.35"));
		assertThat(Geld.mal(new BigDecimal("10.00"), new BigDecimal("0.2344"), 2)).isEqualTo(new BigDecimal("2.34"));
		assertThat(Geld.gerundet(new BigDecimal("5.005"), 2)).isEqualTo(new BigDecimal("5.01"));
		assertThat(Geld.gerundet(new BigDecimal("-5.005"), 2)).isEqualTo(new BigDecimal("-5.01"));
	}

	/** Ohne Nachkommastellen (ISK) wird auf ganze Einheiten gerundet, der Wert behält zwei Stellen wie gespeichert. */
	@Test
	void rundetAufDieStellenDerWaehrung() {
		assertThat(Geld.gerundet(new BigDecimal("12.50"), 0)).isEqualTo(new BigDecimal("13.00"));
		assertThat(Geld.gerundet(new BigDecimal("12.49"), 0)).isEqualTo(new BigDecimal("12.00"));
		assertThat(Geld.mal(new BigDecimal("1000"), new BigDecimal("1.025"), 0)).isEqualTo(new BigDecimal("1025.00"));
		assertThat(Geld.geteilt(new BigDecimal("1000"), 12, 0)).isEqualTo(new BigDecimal("83.00"));
	}

	@Test
	void teiltKaufmaennischGerundet() {
		assertThat(Geld.geteilt(new BigDecimal("40.00"), 12, 2)).isEqualTo(new BigDecimal("3.33"));
		assertThat(Geld.geteilt(new BigDecimal("220.32"), 12, 2)).isEqualTo(new BigDecimal("18.36"));
		assertThat(Geld.geteilt(new BigDecimal("0.30"), 4, 2)).isEqualTo(new BigDecimal("0.08"));
	}

	@Test
	void hoechstensNachkommastellen() {
		assertThat(Geld.hatHoechstens(new BigDecimal("12.50"), 1)).isTrue();
		assertThat(Geld.hatHoechstens(new BigDecimal("12.00"), 0)).isTrue();
		assertThat(Geld.hatHoechstens(new BigDecimal("12.5"), 0)).isFalse();
		assertThat(Geld.hatHoechstens(new BigDecimal("1200"), 0)).isTrue();
	}

}
