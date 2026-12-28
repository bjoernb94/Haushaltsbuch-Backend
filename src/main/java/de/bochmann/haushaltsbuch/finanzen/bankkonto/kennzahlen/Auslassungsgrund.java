package de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen;

/**
 * Warum ein Konto mit Buchungen nicht in der Veränderung im Monat zählt ({@link Finanzuebersicht}), für den Info-Text.
 * Je Konto gilt der erste zutreffende Grund in dieser Reihenfolge. Bedeutung: {@code docs/api/finanzen.md}, Abschnitt
 * „Kennzahlen“.
 */
public enum Auslassungsgrund {

	FESTGELD,
	OHNE_KONTOAUSZUG,
	ALTER_AUSZUG,
	MONAT_NICHT_ABGEDECKT

}
