package de.bochmann.haushaltsbuch.finanzen.buchung;

/** Woher ein bekannter Kontostand stammt. */
enum Kontostandquelle {

	/** Saldo eines Kontoauszugs; hat immer Vorrang (KS-12), lässt sich nicht korrigieren. */
	AUSZUG,

	/** Vom Nutzer eingegeben: bei der ersten Buchung (BE-6) oder beim Import ohne Saldo (KS-3); korrigierbar (KB-7). */
	EINGABE

}
