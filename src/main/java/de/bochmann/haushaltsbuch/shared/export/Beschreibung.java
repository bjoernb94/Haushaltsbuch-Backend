package de.bochmann.haushaltsbuch.shared.export;

import java.util.Locale;

/** Ein Satz je Sprache der Konten. */
public record Beschreibung(String deutsch, String englisch) {

	public String in(Locale sprache) {
		return switch (sprache.getLanguage()) {
			case "de" -> deutsch;
			case "en" -> englisch;
			default -> throw new IllegalArgumentException("No description in language " + sprache.toLanguageTag() + ".");
		};
	}

}
