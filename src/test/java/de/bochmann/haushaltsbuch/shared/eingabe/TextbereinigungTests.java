package de.bochmann.haushaltsbuch.shared.eingabe;

import de.bochmann.haushaltsbuch.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Mit dem {@code JsonMapper} der Anwendung, der auch die Request-Bodys liest. */
@IntegrationTest
class TextbereinigungTests {

	@Autowired
	private JsonMapper jsonMapper;

	record Anfrage(String text, @Unbereinigt String passwort) {
	}

	private Anfrage lesen(String wert) {
		return jsonMapper.readValue("{\"text\": \"%s\", \"passwort\": \"%s\"}".formatted(wert, wert), Anfrage.class);
	}

	@Test
	void trimmtAusserUnbereinigt() {
		assertThat(lesen(" \\t Max  Muster \\n")).isEqualTo(new Anfrage("Max  Muster", " \t Max  Muster \n"));
	}

	@Test
	void leerWirdNullAusserUnbereinigt() {
		assertThat(lesen("")).isEqualTo(new Anfrage(null, ""));
		assertThat(lesen("  ")).isEqualTo(new Anfrage(null, "  "));
	}

	/** Eine Zahl oder ein Wahrheitswert wird nicht still zum Text, auch nicht unbereinigt (ADR 0037). */
	@Test
	void nurStringsSindTexte() {
		for (String wert : new String[] {"12.5", "12", "true"}) {
			assertThatThrownBy(() -> jsonMapper.readValue("{\"text\": %s}".formatted(wert), Anfrage.class)).as(wert)
					.isInstanceOf(MismatchedInputException.class);
			assertThatThrownBy(() -> jsonMapper.readValue("{\"passwort\": %s}".formatted(wert), Anfrage.class))
					.as(wert).isInstanceOf(MismatchedInputException.class);
		}
	}

	@Test
	void nullBleibtNull() {
		assertThat(jsonMapper.readValue("{\"text\": null, \"passwort\": null}", Anfrage.class))
				.isEqualTo(new Anfrage(null, null));
	}

}
