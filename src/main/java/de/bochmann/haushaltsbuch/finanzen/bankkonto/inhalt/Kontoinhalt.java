package de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt;

/**
 * Was an einem Bankkonto hängt und deshalb Angaben sperrt (KB-4, KB-8): Die Währung ist gesperrt, sobald es Buchungen
 * oder einen offenen Import gibt; die IBAN, solange es einen Import gibt, auch einen offenen.
 *
 * @param anzahlBuchungen gespeicherte Buchungen, ohne Anfangsbestand und Ausgleich (die werden nur berechnet)
 * @param offenerImport ein Import, der noch nicht übernommen ist, in jedem Zustand
 * @param importe Importe jeder Art, auch der offene
 */
public record Kontoinhalt(long anzahlBuchungen, boolean offenerImport, long importe) {

	public static Kontoinhalt aus(Kontoauswertung auswertung, Importstand importe) {
		return new Kontoinhalt(auswertung.anzahlBuchungen(), importe.offenerImport() != null, importe.importe());
	}

	public boolean waehrungAenderbar() {
		return anzahlBuchungen == 0 && !offenerImport;
	}

	public boolean ibanAenderbar() {
		return importe == 0;
	}

}
