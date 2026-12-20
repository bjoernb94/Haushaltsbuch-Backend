package de.bochmann.haushaltsbuch.shared.mail;

import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vorlagen unter {@code src/main/resources/mail}, je Sprache eine Textdatei {@code <vorlage>_<sprache>.txt}: erste
 * Zeile Betreff, dann eine Leerzeile und der Text. Platzhalter heißen {@code {name}}.
 * <p>
 * Fehlt eine Sprache oder ein Wert, ist das ein Programmierfehler und die Mail geht nicht raus, statt in der falschen
 * Sprache oder mit Lücken.
 */
class Mailvorlagen {

	private static final Pattern PLATZHALTER = Pattern.compile("\\{(\\w+)}");

	record Inhalt(String betreff, String text) {
	}

	Inhalt fuellen(String vorlage, Locale sprache, Map<String, String> werte) {
		String datei = "mail/" + vorlage + "_" + sprache.getLanguage() + ".txt";
		String[] teile = lesen(datei).split("\n\n", 2);
		if (teile.length < 2 || teile[0].isBlank() || teile[0].contains("\n")) {
			throw new IllegalStateException(datei + " needs a subject line, an empty line and a text.");
		}
		// Zeilenumbrüche aus Werten könnten im Betreff weitere Header einschleusen.
		String betreff = einsetzen(datei, teile[0], werte).replaceAll("\\p{Cntrl}+", " ");
		return new Inhalt(betreff, einsetzen(datei, teile[1], werte));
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
