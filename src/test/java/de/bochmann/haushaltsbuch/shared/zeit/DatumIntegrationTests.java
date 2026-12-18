package de.bochmann.haushaltsbuch.shared.zeit;

import de.bochmann.haushaltsbuch.IntegrationTest;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Datumswerte als String (ADR 0038) mit dem Validator der Anwendung: {@link Datum} in {@link PlausiblesDatum}. */
@IntegrationTest
class DatumIntegrationTests {

	@Autowired
	private Validator validator;

	record Anfrage(@PlausiblesDatum String beginn) {
	}

	private List<String> fehler(String beginn) {
		return validator.validate(new Anfrage(beginn)).stream()
				.map(v -> v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName())
				.sorted()
				.toList();
	}

	@Test
	void musterWieInDerRegel() throws NoSuchMethodException {
		assertThat(Datum.class.getMethod("muster").getDefaultValue()).isEqualTo(Datumswerte.MUSTER);
	}

	@Test
	void nurJJJJMMTTDasEsGibt() {
		for (String wert : new String[] {"2026-12-17", "2024-02-29", "1900-01-01", "0001-01-01"}) {
			assertThat(Datumswerte.gueltig(wert)).as(wert).isTrue();
		}
		for (String wert : new String[] {"", " 2026-12-17", "2026-12-17 ", "17.12.2026", "12/17/2026", "20261217",
				"2026-1-7", "2026-12-17T00:00:00Z", "2026-12-17T00:00", "+2026-12-17", "-2026-12-17", "12026-01-01",
				"2026-02-30", "2025-02-29", "2026-13-01", "2026-00-10", "2026-12-00", "２０２６-12-17", "heute"}) {
			assertThat(Datumswerte.gueltig(wert)).as(wert).isFalse();
		}
	}

	@Test
	void wertAusDemString() {
		assertThat(Datumswerte.wert("2026-12-17")).isEqualTo(LocalDate.of(2026, 12, 17));
		assertThat(Datumswerte.wert(null)).isNull();
	}

	/** Keine Form: nur {@code Datum}; außerhalb der Grenzen nur {@code PlausiblesDatum}. */
	@Test
	void jeVerstossEineRegel() {
		assertThat(fehler("2026-12-17")).isEmpty();
		assertThat(fehler(null)).isEmpty();
		assertThat(fehler("31.12.1899")).containsExactly("Datum");
		assertThat(fehler("")).containsExactly("Datum");
		assertThat(fehler("1899-12-31")).containsExactly("PlausiblesDatum");
	}

}
