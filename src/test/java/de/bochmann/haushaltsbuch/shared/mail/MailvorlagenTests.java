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
	void werteWerdenImHtmlMaskiert() {
		assertThat(vorlagen.fuellen("versandtest", Locale.GERMAN, Map.of("name", "<b>Müller & \"Co\"</b> {name}")).html())
				.contains("<p>Hallo &lt;b&gt;Müller &amp; &quot;Co&quot;&lt;/b&gt; {name},</p>");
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
				.hasMessageContaining("mail/versandtest/fr.txt");
	}

	/** Gilt auch für Vorlagen, die erst noch dazukommen. Text und HTML sagen dasselbe. */
	@Test
	void jedeVorlageGibtEsInAllenSprachen() throws IOException {
		for (String ordner : List.of("src/main/resources/mail", "src/test/resources/mail")) {
			List<Path> vorlagen;
			try (Stream<Path> inhalt = Files.list(Path.of(ordner))) {
				vorlagen = inhalt.filter(Files::isDirectory).toList();
			}
			assertThat(vorlagen).as("Vorlagen in %s", ordner).isNotEmpty();
			for (Path vorlage : vorlagen) {
				try (Stream<Path> dateien = Files.list(vorlage)) {
					assertThat(dateien.map(datei -> datei.getFileName().toString())).as("%s", vorlage)
							.containsExactlyInAnyOrder("de.txt", "de.html", "en.txt", "en.html");
				}
				for (String sprache : List.of("de", "en")) {
					String html = Files.readString(vorlage.resolve(sprache + ".html"));
					String text = Files.readString(vorlage.resolve(sprache + ".txt")).split("\n\n", 2)[1];
					assertThat(woerter(html.replaceAll("<[^>]+>", " "))).as("%s, %s", vorlage, sprache)
							.isEqualTo(woerter(text));
				}
			}
		}
	}

	private static List<String> woerter(String text) {
		return List.of(text.strip().split("\\s+"));
	}

}
