package de.bochmann.haushaltsbuch.finanzen.bankkonto.iban;

import de.bochmann.haushaltsbuch.finanzen.Testibans;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class IbansTests {

	@Test
	void bereinigtLeerzeichenUndKleinschreibung() {
		assertThat(Ibans.bereinigt(" de89 3704 0044\t0532 0130 00 ")).isEqualTo("DE89370400440532013000");
	}

	@ParameterizedTest
	@ValueSource(strings = {"DE89370400440532013000", "NL91ABNA0417164300", "GB82WEST12345698765432",
			"AT611904300234573201", "CH9300762011623852957"})
	void gueltigeIbans(String iban) {
		assertThat(Ibans.gueltig(iban)).isTrue();
	}

	@Test
	void erzeugteTestibansSindGueltig() {
		assertThat(Ibans.gueltig(Testibans.deutsch(Testibans.ING, 1234567890L))).isTrue();
		assertThat(Ibans.gueltig(Ibans.bereinigt(Testibans.eingetippt(Testibans.deutsch(Testibans.ING, 42L)))))
				.isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			// Prüfsumme falsch
			"DE88370400440532013000", "NL92ABNA0417164300",
			// deutsch, aber nicht 22 Zeichen (Prüfsumme passend zur Länge)
			"DE5137040044053201300",
			// deutsch mit Buchstaben in der Kontonummer
			"DE89370400440532O13000",
			// Form
			"", "DE", "DE89", "1289370400440532013000", "DE8937040044053201300012345678901234",
			"DE89 3704 0044 0532 0130 00"})
	void ungueltigeIbans(String iban) {
		assertThat(Ibans.gueltig(iban)).isFalse();
	}

}
