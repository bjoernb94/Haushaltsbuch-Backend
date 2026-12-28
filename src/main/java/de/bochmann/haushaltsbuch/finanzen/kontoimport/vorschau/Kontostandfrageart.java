package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

/** Welche Frage nach dem Kontostand die Vorschau stellt; Bedeutung: {@code docs/api/finanzen.md}, „Import-Vorschau“. */
public enum Kontostandfrageart {

	/** Keine Datei hat einen Saldo, und es ist keiner bekannt (KS-3): Der Nutzer gibt den Kontostand ein. */
	FRAGE,

	/** Der Kontostand ist bekannt, die neueste Datei hat keinen Saldo (KS-13): Der Nutzer vergleicht. */
	VERGLEICH

}
