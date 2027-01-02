package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Ausgleich;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.BerechneteBuchungAntwort;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungKategorieAntwort;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kategorieherkunft;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Eine Buchung in der Liste des Kontos, gespeichert oder berechnet. Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Buchungen auflisten“.
 */
public record MonatsbuchungAntwort(
		@Nullable UUID id,
		@Nullable Long version,
		Buchungsherkunft herkunft,
		@Nullable Buchungskennzeichen kennzeichen,
		@Nullable Buchungsrichtung richtung,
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
		@Nullable Kategorieherkunft kategorieHerkunft,
		boolean nameAenderbar,
		boolean angabenAenderbar,
		boolean loeschbar,
		@Nullable BerechneteBuchungAntwort berechnung) {

	/**
	 * Was sich ändern lässt, folgt aus der Herkunft (BU-1 bis BU-6), bei einem Konto, das der Nutzer nur ansieht,
	 * nichts (HR-3).
	 *
	 * @param kategorie die Kategorie der Buchung ({@link BuchungKategorieAntwort#von}), {@code null}, wenn sie offen ist
	 */
	public static MonatsbuchungAntwort aus(Buchung buchung, List<Auszugszeitraum> abgedeckt, Waehrung waehrung,
			boolean kontoBearbeitbar, @Nullable BuchungKategorieAntwort kategorie) {
		BigDecimal betrag = Geld.fuerAusgabe(buchung.getBetrag(), waehrung.nachkommastellen());
		boolean angabenAenderbar = kontoBearbeitbar && buchung.getHerkunft() == Buchungsherkunft.VON_HAND;
		Bankangaben bank = buchung.getBankangaben();
		return new MonatsbuchungAntwort(buchung.getId(), buchung.getVersion(), buchung.getHerkunft(),
				Buchungsliste.kennzeichen(buchung.getHerkunft(), buchung.getDatum(), abgedeckt),
				Buchungsrichtung.aus(buchung.getBetrag()), betrag.abs(), betrag, buchung.getDatum(),
				buchung.anzeigename(), buchung.getNameLautBank(), buchung.getVerwendungszweck(), bank.buchungstext(),
				bank.mandat(), bank.referenz(), bank.gegenIban(), kategorie, buchung.getKategorieHerkunft(),
				kontoBearbeitbar, angabenAenderbar, angabenAenderbar, null);
	}

	/** Weder änder- noch löschbar (BU-6), ohne Kategorie (AN-10). */
	public static MonatsbuchungAntwort anfangsbestand(KontostandAm anfangsbestand, BerechneteBuchungAntwort berechnung,
			Waehrung waehrung) {
		return berechnet(Buchungsherkunft.ANFANGSBESTAND, anfangsbestand.datum(), anfangsbestand.betrag(), berechnung,
				waehrung);
	}

	/** Weder änder- noch löschbar (BU-6), ohne Kategorie (AN-10). */
	public static MonatsbuchungAntwort ausgleich(Ausgleich ausgleich, Waehrung waehrung) {
		return berechnet(Buchungsherkunft.AUSGLEICH, ausgleich.datum(), ausgleich.betrag(),
				BerechneteBuchungAntwort.aus(ausgleich.herleitung(), waehrung), waehrung);
	}

	private static MonatsbuchungAntwort berechnet(Buchungsherkunft herkunft, LocalDate datum, BigDecimal betrag,
			BerechneteBuchungAntwort berechnung, Waehrung waehrung) {
		BigDecimal ausgabe = Geld.fuerAusgabe(betrag, waehrung.nachkommastellen());
		return new MonatsbuchungAntwort(null, null, herkunft, Buchungsliste.kennzeichen(herkunft, datum, List.of()),
				null, ausgabe.abs(), ausgabe, datum, null, null, null, null, null, null, null, null, null, false, false,
				false, berechnung);
	}

	/** Gespeichert, also Ein- oder Ausgabe; nur diese zählen in der Monatssumme (KO-2). */
	boolean gespeichert() {
		return herkunft.gespeichert();
	}

}
