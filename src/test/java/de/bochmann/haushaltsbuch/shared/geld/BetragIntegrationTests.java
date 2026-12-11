package de.bochmann.haushaltsbuch.shared.geld;

import de.bochmann.haushaltsbuch.IntegrationTest;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** {@link Betrag} und {@link ErlaubteWaehrung} mit der Konfiguration der Anwendung: JSON und Validierung. */
@IntegrationTest
class BetragIntegrationTests {

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private Validator validator;

	record Anfrage(@NotNull @ErlaubteWaehrung String waehrung) {
	}

	@Test
	void jsonMitWertAlsZahl() {
		assertThat(jsonMapper.writeValueAsString(new Betrag(new BigDecimal("12.3"), Waehrung.EUR)))
				.isEqualTo("{\"wert\":12.30,\"waehrung\":\"EUR\"}");
	}

	@Test
	void erlaubteWaehrung() {
		assertThat(validator.validate(new Anfrage("EUR"))).isEmpty();
	}

	/** Ein Feldfehler, kein {@code ANFRAGE_UNGUELTIG}: auch Codes, die es gar nicht gibt. */
	@Test
	void andereWaehrungVorerstUngueltig() {
		for (String waehrung : new String[] {"USD", "XYZ", "eur"}) {
			assertThat(validator.validate(new Anfrage(waehrung))).as(waehrung)
					.extracting(v -> v.getPropertyPath().toString(),
							v -> v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName())
					.containsExactly(tuple("waehrung", "ErlaubteWaehrung"));
		}
	}

}
