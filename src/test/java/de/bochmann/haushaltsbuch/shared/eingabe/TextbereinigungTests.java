package de.bochmann.haushaltsbuch.shared.eingabe;

import de.bochmann.haushaltsbuch.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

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

	@Test
	void nullBleibtNull() {
		assertThat(jsonMapper.readValue("{\"text\": null, \"passwort\": null}", Anfrage.class))
				.isEqualTo(new Anfrage(null, null));
	}

}
