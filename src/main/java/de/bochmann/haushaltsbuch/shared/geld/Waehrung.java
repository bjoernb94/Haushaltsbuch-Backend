package de.bochmann.haushaltsbuch.shared.geld;

import java.util.Currency;

/**
 * Die Währungen, die die Anwendung unterstützt, für den Haushalt wie für Fachobjekte (ADR 0030), in der Reihenfolge
 * des Designs. Für alle führt die EZB Referenzkurse ({@code shared.wechselkurse}). In der OpenAPI ein benanntes
 * Schema, aus dem die SPA die Liste bekommt. In Anfragen ist die Währung trotzdem ein {@code String} mit
 * {@link ErlaubteWaehrung}, damit ein unbekannter Wert ein Feldfehler wird; deren Liste muss mit diesem Enum
 * übereinstimmen (Test).
 */
public enum Waehrung {

	EUR, USD, GBP, CHF, DKK, SEK, NOK, PLN, CZK, HUF, RON, ISK, TRY;

	private final int nachkommastellen = Currency.getInstance(name()).getDefaultFractionDigits();

	/** Die Währung zum ISO-Code aus einer geprüften Anfrage ({@link ErlaubteWaehrung}). */
	public static Waehrung aus(String code) {
		return valueOf(code);
	}

	/**
	 * Nach ISO 4217 ({@link Currency#getDefaultFractionDigits()}): 2, bei {@code ISK} 0; nie mehr als
	 * {@link Geld#NACHKOMMASTELLEN}. Beträge mit mehr Stellen sind ungültig ({@link Nachkommastellen}), gerundet wird
	 * auf diese Stellen.
	 */
	public int nachkommastellen() {
		return nachkommastellen;
	}

}
