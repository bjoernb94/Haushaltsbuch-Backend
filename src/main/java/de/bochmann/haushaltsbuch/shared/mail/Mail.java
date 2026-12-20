package de.bochmann.haushaltsbuch.shared.mail;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Eine Mail an einen Empfänger, Betreff und Inhalt aus einer Vorlage.
 *
 * @param vorlage Name der Vorlage, siehe {@link Mailvorlagen}
 * @param sprache Sprache des Kontos (ADR 0036); ein {@link Locale}, weil {@code shared} das Modul {@code nutzer} nicht
 *                kennt
 * @param werte   Wert je Platzhalter der Vorlage
 */
public record Mail(String empfaenger, String vorlage, Locale sprache, Map<String, String> werte,
		List<Anhang> anhaenge) {

	public Mail {
		werte = Map.copyOf(werte);
		anhaenge = List.copyOf(anhaenge);
	}

	/** Ohne Empfänger und Werte, damit keine personenbezogenen Daten ins Log geraten. */
	@Override
	public String toString() {
		return "Mail[vorlage=%s, sprache=%s, anhaenge=%s]".formatted(vorlage, sprache.toLanguageTag(), anhaenge);
	}

}
