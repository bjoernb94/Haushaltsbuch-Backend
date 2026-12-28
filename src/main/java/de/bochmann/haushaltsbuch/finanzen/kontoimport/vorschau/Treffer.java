package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

/**
 * Wie sicher eine gelesene Buchung schon im Konto steht (Spec „Dubletten“); Regeln: {@link Dublettenabgleich},
 * Bedeutung: {@code docs/api/finanzen.md}, Abschnitt „Dubletten“.
 */
public enum Treffer {

	/** Gleicher Tag, gleicher Betrag, gleicher Text. */
	EINDEUTIG,

	/** Gleicher Betrag wie eine Buchung von Hand, die noch in keinem Auszug steht. */
	UNSICHER_VON_HAND,

	/** Gleicher Tag und Betrag wie eine Buchung aus einem Auszug, anderer Text. */
	UNSICHER_SCHON_IMPORTIERT

}
