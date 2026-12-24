package de.bochmann.haushaltsbuch.finanzen.bankkonto;

/**
 * Was an einem Bankkonto hängt und deshalb Angaben sperrt (KB-4, KB-8): Die Währung ist gesperrt, sobald es Buchungen
 * oder einen offenen Import gibt; die IBAN, solange es einen Import gibt, auch einen offenen.
 *
 * @param anzahlBuchungen gespeicherte Buchungen, ohne Anfangsbestand und Ausgleich (die werden nur berechnet)
 * @param offenerImport ein Import, der noch gelesen wird oder auf Prüfung wartet
 * @param importe Importe jeder Art, auch der offene
 */
record Kontoinhalt(long anzahlBuchungen, boolean offenerImport, long importe) {

	/**
	 * Solange es Buchungen und Importe noch nicht gibt, ist jedes Konto leer. Gezählt wird mit
	 * <a href="https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/320">#320</a> (Buchungen) und
	 * <a href="https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/322">#322</a> (Importe).
	 */
	static final Kontoinhalt LEER = new Kontoinhalt(0, false, 0);

	boolean waehrungAenderbar() {
		return anzahlBuchungen == 0 && !offenerImport;
	}

	boolean ibanAenderbar() {
		return importe == 0;
	}

}
