package de.bochmann.haushaltsbuch.shared.geld;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Currency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BetragTests {

	private static final Currency USD = Currency.getInstance("USD");

	@Test
	void ergaenztNachkommastellen() {
		assertThat(Betrag.euro("12.3").wert()).isEqualTo(new BigDecimal("12.30"));
		assertThat(Betrag.euro("12")).isEqualTo(Betrag.euro("12.00"));
	}

	@Test
	void rundetNichtStillschweigend() {
		// Mehr als zwei Nachkommastellen lehnt die Validierung ab (siehe BetragIntegrationTests).
		assertThat(Betrag.euro("12.345").wert()).isEqualTo(new BigDecimal("12.345"));
	}

	@Test
	void rechnet() {
		assertThat(Betrag.euro("10.00").plus(Betrag.euro("2.50"))).isEqualTo(Betrag.euro("12.50"));
		assertThat(Betrag.euro("10.00").minus(Betrag.euro("12.50"))).isEqualTo(Betrag.euro("-2.50"));
		assertThat(Betrag.euro("-2.50").negiert()).isEqualTo(Betrag.euro("2.50"));
		assertThat(Betrag.euro("-0.01").kleinerNull()).isTrue();
		assertThat(Betrag.nullIn(Betrag.EUR)).isEqualTo(Betrag.euro("0"));
	}

	@Test
	void rundetKaufmaennisch() {
		assertThat(Betrag.euro("10.00").mal(new BigDecimal("0.2345"))).isEqualTo(Betrag.euro("2.35"));
		assertThat(Betrag.euro("-10.00").mal(new BigDecimal("0.2345"))).isEqualTo(Betrag.euro("-2.35"));
		assertThat(Betrag.euro("10.00").mal(new BigDecimal("0.2344"))).isEqualTo(Betrag.euro("2.34"));
	}

	@Test
	void rechnetUngerundetUndRundetAmEnde() {
		var haelfte = Betrag.euro("10.01").malUngerundet(new BigDecimal("0.5"));

		assertThat(haelfte.wert()).isEqualTo(new BigDecimal("5.005"));
		assertThat(haelfte.plus(haelfte).gerundet()).isEqualTo(Betrag.euro("10.01"));
		assertThat(haelfte.gerundet()).isEqualTo(Betrag.euro("5.01"));
		assertThat(Betrag.euro("-5.005").gerundet()).isEqualTo(Betrag.euro("-5.01"));
	}

	@Test
	void teiltKaufmaennischGerundet() {
		assertThat(Betrag.euro("40.00").geteilt(12)).isEqualTo(Betrag.euro("3.33"));
		assertThat(Betrag.euro("220.32").geteilt(12)).isEqualTo(Betrag.euro("18.36"));
		assertThat(Betrag.euro("0.30").geteilt(4)).isEqualTo(Betrag.euro("0.08"));
	}

	@Test
	void verrechnetKeineUnterschiedlichenWaehrungen() {
		assertThatThrownBy(() -> Betrag.euro("1.00").plus(new Betrag(BigDecimal.ONE, USD)))
				.isInstanceOf(IllegalArgumentException.class);
	}

	/** Wert und Währung prüft die Validierung ({@code NotNull}), nicht der Konstruktor (siehe BetragIntegrationTests). */
	@Test
	void unvollstaendigBisZurValidierung() {
		assertThat(new Betrag(null, Betrag.EUR).wert()).isNull();
		assertThat(new Betrag(BigDecimal.ONE, null).wert()).isEqualTo(new BigDecimal("1.00"));
	}

}
