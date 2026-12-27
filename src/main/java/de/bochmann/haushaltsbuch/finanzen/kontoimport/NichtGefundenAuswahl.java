package de.bochmann.haushaltsbuch.finanzen.kontoimport;

/**
 * Was mit einer Buchung von Hand geschieht, die in den Auszügen fehlt (PR-10, KS-11); Bedeutung:
 * {@code docs/api/finanzen.md}, Abschnitt „Nicht gefundene Buchungen“.
 */
public enum NichtGefundenAuswahl {

	BEHALTEN,

	LOESCHEN

}
