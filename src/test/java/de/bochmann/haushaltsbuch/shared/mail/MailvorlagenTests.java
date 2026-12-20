package de.bochmann.haushaltsbuch.shared.mail;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MailvorlagenTests {

	private final Mailvorlagen vorlagen = new Mailvorlagen();

	@Test
	void werteWerdenWoertlichEingesetzt() {
		assertThat(vorlagen.fuellen("versandtest", Locale.GERMAN, Map.of("name", "{name} $1")).text())
				.startsWith("Hallo {name} $1,");
	}

	@Test
	void zeilenumbruchImWertBleibtNichtImBetreff() {
		assertThat(vorlagen.fuellen("versandtest", Locale.GERMAN, Map.of("name", "Erika\r\nBcc: x@example.org")).betreff())
				.isEqualTo("Testmail für Erika Bcc: x@example.org");
	}

	@Test
	void fehlenderWertIstEinFehler() {
		assertThatThrownBy(() -> vorlagen.fuellen("versandtest", Locale.GERMAN, Map.of()))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("{name}");
	}

	@Test
	void fehlendeSpracheIstEinFehler() {
		assertThatThrownBy(() -> vorlagen.fuellen("versandtest", Locale.FRENCH, Map.of("name", "Erika")))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("mail/versandtest_fr.txt");
	}

	/** Gilt auch für Vorlagen, die erst noch dazukommen; die Anwendung selbst hat anfangs keine. */
	@Test
	void jedeVorlageGibtEsInAllenSprachen() throws IOException {
		for (String ordner : List.of("src/main/resources/mail", "src/test/resources/mail")) {
			if (Files.notExists(Path.of(ordner))) {
				continue;
			}
			try (Stream<Path> dateien = Files.list(Path.of(ordner))) {
				assertThat(dateien.map(datei -> datei.getFileName().toString()).toList()).allSatisfy(datei -> {
					assertThat(datei).matches("[a-z-]+_(de|en)\\.txt");
					String vorlage = datei.substring(0, datei.indexOf('_'));
					assertThat(Path.of(ordner, vorlage + "_de.txt")).exists();
					assertThat(Path.of(ordner, vorlage + "_en.txt")).exists();
				});
			}
		}
	}

}
