package de.bochmann.haushaltsbuch.finanzen.buchung;

/**
 * Woher die Kategorie einer Buchung kommt; eine Buchung ohne Kategorie ist offen und hat keine Herkunft. Eine von Hand
 * gesetzte gewinnt gegen jede Regel.
 */
public enum Kategorieherkunft {

	/** Vom Nutzer gewählt, beim Erfassen, Ändern oder gemeinsamen Zuordnen. */
	VON_HAND,

	/** Von einer Regel zugeordnet. */
	REGEL

}
