package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

/**
 * Woraus ein Anfangsbestand oder Ausgleich berechnet ist, für den Info-Knopf (BU-6). Bedeutung und Felder je Grund:
 * {@code docs/api/finanzen.md}, Abschnitt „Berechnete Buchungen“.
 */
public enum Berechnungsgrund {

	/** Aus dem Kontostand, den der Nutzer eingegeben hat (KS-3, KS-13). */
	EINGEGEBENER_KONTOSTAND,

	/** Anfangsbestand aus dem Anfangssaldo des ältesten Auszugs (KS-2). */
	AELTESTER_AUSZUG,

	/** Ausgleich für eine Lücke zwischen zwei Auszügen (KS-5). */
	FEHLENDE_AUSZUEGE,

	/** Ausgleich, weil der Endsaldo einer Datei nicht zu ihren Buchungen passt (KS-16). */
	UNVOLLSTAENDIGER_AUSZUG

}
