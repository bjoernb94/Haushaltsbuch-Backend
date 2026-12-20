package de.bochmann.haushaltsbuch.shared.mail;

import org.springframework.core.io.ClassPathResource;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Vorlagen unter {@code src/main/resources/mail} (ADR 0042): je Vorlage ein Ordner, darin je Sprache zwei Dateien mit
 * demselben Wortlaut:
 * <ul>
 *   <li>{@code <vorlage>/<sprache>.txt}: erste Zeile Betreff, dann eine Leerzeile und der Text</li>
 *   <li>{@code <vorlage>/<sprache>.html}: der Inhalt der Karte, nach der Zeile {@value #FUSS} der Satz darunter. Kopf
 *   mit Logo und Karte kommen aus {@code rahmen.html}.</li>
 * </ul>
 * Was alle Mails nutzen ({@code rahmen.html}, {@code logo.png}), liegt direkt in {@code mail}. Platzhalter heißen {@code {name}}; im HTML werden die Werte maskiert.
 * <p>
 * Fehlt eine Sprache oder ein Wert, ist das ein Programmierfehler und die Mail geht nicht raus, statt in der falschen
 * Sprache oder mit Lücken.
 */
class Mailvorlagen {

	private static final String RAHMEN = "mail/rahmen.html";

	private static final Pattern PLATZHALTER = Pattern.compile("\\{(\\w+)}");

	private static final String FUSS = "<!-- fuss -->";

	record Inhalt(String betreff, String text, String html) {
	}

	Inhalt fuellen(String vorlage, Locale sprache, Map<String, String> werte) {
		String name = "mail/" + vorlage + "/" + sprache.getLanguage();
		String datei = name + ".txt";
		String[] teile = lesen(datei).split("\n\n", 2);
		if (teile.length < 2 || teile[0].isBlank() || teile[0].contains("\n")) {
			throw new IllegalStateException(datei + " needs a subject line, an empty line and a text.");
		}
		// Zeilenumbrüche aus Werten könnten im Betreff weitere Header einschleusen.
		String betreff = einsetzen(datei, teile[0], werte).replaceAll("\\p{Cntrl}+", " ");
		return new Inhalt(betreff, einsetzen(datei, teile[1], werte), html(name + ".html", sprache, betreff, werte));
	}

	private static String html(String datei, Locale sprache, String betreff, Map<String, String> werte) {
		Map<String, String> maskiert = werte.entrySet().stream()
				.collect(Collectors.toMap(Map.Entry::getKey, eintrag -> maskiert(eintrag.getValue())));
		String[] teile = lesen(datei).split(FUSS, -1);
		if (teile.length != 2) {
			throw new IllegalStateException(datei + " needs exactly one line " + FUSS + ".");
		}
		return einsetzen(RAHMEN, lesen(RAHMEN), Map.of(
				"sprache", sprache.getLanguage(),
				"betreff", maskiert(betreff),
				"inhalt", einsetzen(datei, teile[0].strip(), maskiert),
				"fuss", einsetzen(datei, teile[1].strip(), maskiert)));
	}

	private static String maskiert(String wert) {
		return HtmlUtils.htmlEscape(wert, StandardCharsets.UTF_8.name());
	}

	private static String lesen(String datei) {
		ClassPathResource resource = new ClassPathResource(datei);
		if (!resource.exists()) {
			throw new IllegalStateException("Mail template " + datei + " does not exist.");
		}
		try {
			return resource.getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n");
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot read mail template " + datei + ".", e);
		}
	}

	/** In einem Durchgang, damit geschweifte Klammern in einem Wert kein Platzhalter werden. */
	private static String einsetzen(String datei, String text, Map<String, String> werte) {
		return PLATZHALTER.matcher(text).replaceAll(treffer -> {
			String wert = werte.get(treffer.group(1));
			if (wert == null) {
				throw new IllegalStateException("No value for {" + treffer.group(1) + "} in " + datei + ".");
			}
			return Matcher.quoteReplacement(wert);
		});
	}

}
