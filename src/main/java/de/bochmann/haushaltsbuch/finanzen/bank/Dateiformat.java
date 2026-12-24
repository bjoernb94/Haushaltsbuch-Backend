package de.bochmann.haushaltsbuch.finanzen.bank;

/**
 * Format eines Kontoauszugs, für das die Bibliothek einen Leser hat. Eigener Typ statt dem der Bibliothek (ADR 0043);
 * die Namen sind dieselben, das prüft {@code BankenTests}.
 */
public enum Dateiformat {

	CSV,

	PDF,

	/** XML nach CAMT.053, mit Salden. */
	CAMT_053

}
