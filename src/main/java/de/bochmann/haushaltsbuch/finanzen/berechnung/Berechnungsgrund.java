package de.bochmann.haushaltsbuch.finanzen.berechnung;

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

	/**
	 * Ausgleich, weil ein Saldo nicht zu den Buchungen davor passt, ohne dass Tage fehlen: der Endsaldo einer Datei
	 * (KS-16) oder der Anfangssaldo eines Auszugs, der an einen anderen anschließt oder ihn überschneidet.
	 */
	UNVOLLSTAENDIGER_AUSZUG

}
