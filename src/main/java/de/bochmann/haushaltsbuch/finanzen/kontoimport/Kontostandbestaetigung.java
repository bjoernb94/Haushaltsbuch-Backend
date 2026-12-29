package de.bochmann.haushaltsbuch.finanzen.kontoimport;

/**
 * Die Antwort auf den Kontostand-Vergleich der Vorschau (KS-13); Bedeutung: {@code docs/api/finanzen.md}, Abschnitt
 * „Entscheidungen speichern“.
 */
public enum Kontostandbestaetigung {

	/** Der berechnete Kontostand stimmt; er wird zum bekannten. */
	JA,

	/** In der Banking-App steht ein anderer Betrag; mit ihm wird gerechnet, sobald er eingegeben ist. */
	NEIN

}
