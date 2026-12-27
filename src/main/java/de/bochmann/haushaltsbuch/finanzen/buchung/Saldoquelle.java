package de.bochmann.haushaltsbuch.finanzen.buchung;

/** Woher ein {@link Saldo} stammt. */
enum Saldoquelle {

	/** Aus einem Kontoauszug; hat immer Vorrang (KS-12), lässt sich nicht korrigieren. */
	AUSZUG,

	/**
	 * Vom Nutzer eingegeben: bei der ersten Buchung (BE-6) oder beim Import als Endsaldo der neuesten Datei (KS-3,
	 * KS-13); korrigierbar (KB-7).
	 */
	EINGABE

}
