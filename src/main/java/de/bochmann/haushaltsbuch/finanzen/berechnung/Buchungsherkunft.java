package de.bochmann.haushaltsbuch.finanzen.berechnung;

/**
 * Woher eine Buchung kommt. Gespeichert werden nur {@link #IMPORT} und {@link #VON_HAND}; Anfangsbestand und Ausgleich
 * berechnet {@link Kontoberechnung} beim Lesen (ADR 0014) und kennzeichnet sie so (KS-7).
 */
public enum Buchungsherkunft {

	/** Aus einem Kontoauszug; steht damit in einem Auszug. */
	IMPORT,

	/** Vom Nutzer erfasst; zählt sofort im Kontostand mit (KS-10). */
	VON_HAND,

	/** Berechnet: alles vor der ersten Buchung (KS-1). */
	ANFANGSBESTAND,

	/** Berechnet: schließt eine Lücke zwischen zwei Auszügen (KS-5). */
	AUSGLEICH;

	/** Ob die Buchung gespeichert wird, statt berechnet. */
	public boolean gespeichert() {
		return this == IMPORT || this == VON_HAND;
	}

}
