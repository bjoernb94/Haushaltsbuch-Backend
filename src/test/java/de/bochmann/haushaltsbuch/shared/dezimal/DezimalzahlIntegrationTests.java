package de.bochmann.haushaltsbuch.shared.dezimal;

import de.bochmann.haushaltsbuch.IntegrationTest;
import jakarta.validation.Validator;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dezimalwerte als Dezimal-String (ADR 0037) mit der Konfiguration der Anwendung: {@link Dezimalzahl} und die Regeln
 * für Strings aus {@link Dezimalzahlen} im Validator, {@link DezimalzahlAusgabe} im {@code JsonMapper}.
 */
@IntegrationTest
class DezimalzahlIntegrationTests {

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private Validator validator;

	record Anfrage(
			@Dezimalzahl @Positive @Digits(integer = 17, fraction = 2) String betrag,
			@Dezimalzahl @DecimalMin("1") @DecimalMax(value = "100", inclusive = false)
			@Digits(integer = 3, fraction = 1) String prozent) {
	}

	private List<String> fehler(String betrag, String prozent) {
		return validator.validate(new Anfrage(betrag, prozent)).stream()
				.map(v -> v.getPropertyPath() + " " + v.getConstraintDescriptor().getAnnotation().annotationType()
						.getSimpleName())
				.sorted()
				.toList();
	}

	@Test
	void musterWieInDerRegel() throws NoSuchMethodException {
		assertThat(Dezimalzahl.class.getMethod("muster").getDefaultValue()).isEqualTo(Dezimalzahlen.MUSTER);
	}

	@Test
	void kanonischeFormGueltig() {
		for (String wert : new String[] {"0", "12", "12.5", "12.50", "-3.25", "007", "1234567.89"}) {
			assertThat(Dezimalzahlen.gueltig(wert)).as(wert).isTrue();
		}
		for (String wert : new String[] {"", " 12", "12,50", "1.234,50", "1,234.50", "1e3", "1E+3", "+1", ".5", "12.",
				"--1", "abc", "١٢"}) {
			assertThat(Dezimalzahlen.gueltig(wert)).as(wert).isFalse();
		}
	}

	/** Nicht in kanonischer Form: nur {@code Dezimalzahl}, nicht zusätzlich jede andere Regel des Felds. */
	@Test
	void ungueltigerStringNurDezimalzahl() {
		assertThat(fehler("12,50", "1e1")).containsExactly("betrag Dezimalzahl", "prozent Dezimalzahl");
		assertThat(fehler("abc", "-x")).containsExactly("betrag Dezimalzahl", "prozent Dezimalzahl");
	}

	/** Die Regeln für Zahlen gelten für den Wert des Strings wie für einen {@code BigDecimal}. */
	@Test
	void regelnFuerZahlenAmString() {
		assertThat(fehler("12.50", "50.0")).isEmpty();
		assertThat(fehler("12.5000", "100.00")).containsExactly("prozent DecimalMax");
		assertThat(fehler("0.00", "0.9")).containsExactly("betrag Positive", "prozent DecimalMin");
		assertThat(fehler("-1", "1")).containsExactly("betrag Positive");
		assertThat(fehler("12.505", "33.33")).containsExactly("betrag Digits", "prozent Digits");
		assertThat(fehler("123456789012345678", "1")).containsExactly("betrag Digits");
		assertThat(fehler("12345678901234567.00", "99.9")).isEmpty();
	}

	@Test
	void nullGiltAlsFehlend() {
		assertThat(fehler(null, null)).isEmpty();
	}

	/** Als String mit den Stellen des Werts, nie mit Exponent. */
	@Test
	void ausgabeAlsDezimalString() {
		assertThat(jsonMapper.writeValueAsString(new BigDecimal("1234.50"))).isEqualTo("\"1234.50\"");
		assertThat(jsonMapper.writeValueAsString(new BigDecimal("12500"))).isEqualTo("\"12500\"");
		assertThat(jsonMapper.writeValueAsString(new BigDecimal("1E+3"))).isEqualTo("\"1000\"");
		assertThat(jsonMapper.writeValueAsString(new BigDecimal("-0.10"))).isEqualTo("\"-0.10\"");
	}

}
