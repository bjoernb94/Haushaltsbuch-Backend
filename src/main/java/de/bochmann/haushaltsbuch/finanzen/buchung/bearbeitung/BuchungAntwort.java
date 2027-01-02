package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungKategorieAntwort;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kategorieherkunft;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Eine gespeicherte Buchung. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchung“. */
record BuchungAntwort(
		UUID id,
		long version,
		UUID bankkontoId,
		Buchungsherkunft herkunft,
		Buchungsrichtung richtung,
		BigDecimal betrag,
		BigDecimal betragMitVorzeichen,
		LocalDate datum,
		@Nullable String name,
		@Nullable String nameLautBank,
		@Nullable String verwendungszweck,
		@Nullable String buchungstext,
		@Nullable String mandat,
		@Nullable String referenz,
		@Nullable String gegenIban,
		@Nullable BuchungKategorieAntwort kategorie,
		@Nullable Kategorieherkunft kategorieHerkunft) {

	/**
	 * Beträge mit den Nachkommastellen der Währung des Kontos.
	 *
	 * @param kategorie die Kategorie der Buchung ({@link BuchungKategorieAntwort#von}), {@code null}, wenn sie offen ist
	 */
	static BuchungAntwort aus(Buchung buchung, Waehrung waehrung, @Nullable BuchungKategorieAntwort kategorie) {
		BigDecimal betrag = Geld.fuerAusgabe(buchung.getBetrag(), waehrung.nachkommastellen());
		Bankangaben bank = buchung.getBankangaben();
		return new BuchungAntwort(buchung.getId(), buchung.getVersion(), buchung.getBankkontoId(),
				buchung.getHerkunft(), buchung.richtung(), betrag.abs(), betrag, buchung.getDatum(),
				buchung.anzeigename(), buchung.getNameLautBank(), buchung.getVerwendungszweck(), bank.buchungstext(),
				bank.mandat(), bank.referenz(), bank.gegenIban(), kategorie, buchung.getKategorieHerkunft());
	}

}
