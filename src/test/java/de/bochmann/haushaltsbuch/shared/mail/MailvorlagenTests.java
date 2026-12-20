package de.bochmann.haushaltsbuch.shared.mail;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
				.hasMessageContaining("mail/versandtest_fr.txt");
	}

	/** Gilt auch für Vorlagen, die erst noch dazukommen. Text und HTML sagen dasselbe. */
	@Test
	void jedeVorlageGibtEsInAllenSprachen() throws IOException {
		for (String ordner : List.of("src/main/resources/mail", "src/test/resources/mail")) {
			try (Stream<Path> dateien = Files.list(Path.of(ordner))) {
				List<String> namen = dateien.map(datei -> datei.getFileName().toString())
						.filter(datei -> !Set.of("rahmen.html", "logo.png").contains(datei))
						.toList();
				assertThat(namen).isNotEmpty().allSatisfy(datei -> {
					assertThat(datei).matches("[a-z-]+_(de|en)\\.(txt|html)");
					String vorlage = datei.substring(0, datei.indexOf('_'));
					for (String sprache : List.of("de", "en")) {
						assertThat(woerter(Files.readString(Path.of(ordner, vorlage + "_" + sprache + ".html"))
								.replaceAll("<[^>]+>", " ")))
								.as("%s_%s", vorlage, sprache)
								.isEqualTo(woerter(Files.readString(Path.of(ordner, vorlage + "_" + sprache + ".txt"))
										.split("\n\n", 2)[1]));
					}
				});
			}
		}
	}

	private static List<String> woerter(String text) {
		return List.of(text.strip().split("\\s+"));
	}

}
