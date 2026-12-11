package de.bochmann.haushaltsbuch.shared.geld;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BetragTests {

	private static Betrag euro(String wert) {
		return new Betrag(new BigDecimal(wert), Waehrung.EUR);
	}

	@Test
	void ergaenztNachkommastellen() {
		assertThat(euro("12.3").wert()).isEqualTo(new BigDecimal("12.30"));
		assertThat(euro("12")).isEqualTo(euro("12.00"));
	}

	@Test
	void summiertUndRundetAmEnde() {
		var haelfte = euro("5.005");

		assertThat(haelfte.plus(haelfte)).isEqualTo(euro("10.010"));
		assertThat(haelfte.gerundet()).isEqualTo(euro("5.01"));
		assertThat(euro("-5.005").gerundet()).isEqualTo(euro("-5.01"));
		assertThat(Betrag.nullIn(Waehrung.EUR)).isEqualTo(euro("0"));
	}

	@Test
	void rundetAufDieStellenDerWaehrung() {
		assertThat(new Betrag(new BigDecimal("12499.5"), Waehrung.ISK).gerundet())
				.isEqualTo(new Betrag(new BigDecimal("12500"), Waehrung.ISK));
		assertThat(Waehrung.ISK.nachkommastellen()).isZero();
		assertThat(Waehrung.USD.nachkommastellen()).isEqualTo(2);
	}

	@Test
	void vollstaendig() {
		assertThatThrownBy(() -> new Betrag(null, Waehrung.EUR)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> new Betrag(BigDecimal.ONE, null)).isInstanceOf(NullPointerException.class);
	}

	/** Dieselbe Liste in derselben Reihenfolge in der Fehlerantwort und der OpenAPI ({@code parameter.waehrungen}) wie im Schema. */
	@Test
	void erlaubteWaehrungenWieDasEnum() throws NoSuchMethodException {
		var waehrungen = (String[]) ErlaubteWaehrung.class.getMethod("waehrungen").getDefaultValue();

		assertThat(waehrungen).containsExactly(
				Arrays.stream(Waehrung.values()).map(Waehrung::name).toArray(String[]::new));
	}

}
