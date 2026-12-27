package de.bochmann.haushaltsbuch.finanzen.kontoimport;

/**
 * Die Auswahl für alle Dubletten einer Datei in der Vorschau (PR-3, PR-11); Bedeutung: {@code docs/api/finanzen.md},
 * Abschnitt „Dubletten“.
 */
public enum Dateiauswahl {

	/** Jede Dublette wird mit ihrem Gegenstück eine Buchung. */
	ZUSAMMENFUEHREN,

	/** Jede Dublette wird zusätzlich als Buchung angelegt. */
	BEIDE_BEHALTEN,

	/** Die Datei zählt nicht, mit Zeitraum und Saldo; nur bei einer Datei, die nur aus Dubletten besteht. */
	AUSLASSEN

}
