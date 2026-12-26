package de.bochmann.haushaltsbuch.finanzen.berechnung;

import java.math.BigDecimal;

/**
 * Ob eine Buchung Geld vom Konto nimmt oder bringt. Bestimmt allein das Vorzeichen, der Betrag wird ohne eingegeben
 * (BE-4); gespeichert ist der Betrag mit Vorzeichen.
 */
public enum Buchungsrichtung {

	AUSGABE,

	EINNAHME;

	/** Aus dem Vorzeichen; ein Betrag von 0 (nur aus einem Auszug möglich) zählt als Einnahme. */
	public static Buchungsrichtung aus(BigDecimal betragMitVorzeichen) {
		return betragMitVorzeichen.signum() < 0 ? AUSGABE : EINNAHME;
	}

}
