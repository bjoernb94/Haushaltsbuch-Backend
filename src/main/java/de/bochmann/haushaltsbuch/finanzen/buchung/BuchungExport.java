package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Buchungen und ihre Kontoauszüge aus den Bankkonten, die der Nutzer sehen darf ({@code finanzen.bankkonto.Bankkonten}),
 * für den Datenexport; Anfangsbestand und Ausgleich sind berechnet und fehlen. Je Buchung zwei Namen: der eigene und
 * der laut Bank. Die Auszüge selbst exportiert {@code finanzen.kontoimport}, die Salden {@code finanzen.saldo}.
 */
@Component
class BuchungExport implements Exportquelle {

	private static final Beschreibung BUCHUNGEN = new Beschreibung(
			"Buchungen deiner Bankkonten, Beträge mit Vorzeichen (Ausgaben negativ); herkunft: IMPORT (aus einem"
					+ " Kontoauszug) oder VON_HAND; name ist dein eigener Name, name_laut_bank der aus dem Kontoauszug;"
					+ " urspruengliches_datum, urspruenglicher_verwendungszweck und urspruenglicher_name hatte eine Buchung"
					+ " von Hand, bevor sie beim Import mit einer aus dem Kontoauszug zusammengeführt wurde; buchungstext,"
					+ " mandat, referenz und gegen_iban (IBAN der Gegenseite) nennt die Bank im Kontoauszug, wenn vorhanden;"
					+ " kategorie_id ist die Kategorie aus kategorien.csv, leer ohne Kategorie, kategorie_herkunft VON_HAND"
					+ " (von dir gewählt) oder REGEL (von einer Regel zugeordnet)",
			"bookings of your bank accounts, amounts signed (expenses negative); herkunft (origin): IMPORT (from a bank"
					+ " statement) or VON_HAND (entered by hand); name is your own name, name_laut_bank the one from the"
					+ " statement; urspruengliches_datum, urspruenglicher_verwendungszweck and urspruenglicher_name (original"
					+ " date, purpose and name) are those of a booking entered by hand before an import merged it with one"
					+ " from a statement; buchungstext (booking type), mandat (direct debit mandate), referenz (reference) and"
					+ " gegen_iban (IBAN of the other party) are given by the bank in the statement, if any; kategorie_id is the"
					+ " category from kategorien.csv, empty without a category, kategorie_herkunft (origin of the"
					+ " category) VON_HAND (chosen by you) or REGEL (assigned by a rule)");

	private static final Beschreibung ZUORDNUNGEN = new Beschreibung(
			"in welchen Kontoauszügen (kontoauszuege.csv) eine Buchung steht, auch mehreren",
			"which bank statements (kontoauszuege.csv) a booking appears in, possibly several");

	private final Bankkonten bankkonten;

	private final BuchungRepository buchungen;

	BuchungExport(Bankkonten bankkonten, BuchungRepository buchungen) {
		this.bankkonten = bankkonten;
		this.buchungen = buchungen;
	}

	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		Map<UUID, Waehrung> waehrungen = bankkonten.sichtbare(nutzerId).stream()
				.collect(Collectors.toMap(Kontobezug::id, Kontobezug::waehrung));
		List<Buchung> alle = waehrungen.isEmpty() ? List.of() : buchungen.findFuerExport(waehrungen.keySet());
		List<List<Object>> buchungszeilen = alle.stream()
				.map(buchung -> zeile(buchung, waehrungen.get(buchung.getBankkontoId())))
				.toList();
		List<List<Object>> zuordnungen = alle.stream()
				.flatMap(buchung -> buchung.getKontoauszuege().stream().sorted()
						.map(auszug -> List.<Object>of(buchung.getId(), auszug)))
				.toList();
		return List.of(
				new Exportdatei("buchungen", BUCHUNGEN,
						List.of("id", "bankkonto_id", "datum", "betrag", "waehrung", "name", "name_laut_bank",
								"verwendungszweck", "herkunft", "angelegt_am", "geaendert_am", "urspruengliches_datum",
								"urspruenglicher_verwendungszweck", "urspruenglicher_name", "buchungstext", "mandat",
								"referenz", "gegen_iban", "kategorie_id", "kategorie_herkunft"),
						buchungszeilen),
				new Exportdatei("buchungen_kontoauszuege", ZUORDNUNGEN, List.of("buchung_id", "kontoauszug_id"),
						zuordnungen));
	}

	private static List<Object> zeile(Buchung buchung, Waehrung waehrung) {
		Bankangaben bank = buchung.getBankangaben();
		return Arrays.asList(buchung.getId(), buchung.getBankkontoId(), buchung.getDatum(),
				Geld.fuerAusgabe(buchung.getBetrag(), waehrung.nachkommastellen()), waehrung, buchung.getName(),
				buchung.getNameLautBank(), buchung.getVerwendungszweck(), buchung.getHerkunft(),
				buchung.getAngelegtAm(), buchung.getGeaendertAm(), buchung.getUrspruenglichesDatum(),
				buchung.getUrspruenglicherVerwendungszweck(), buchung.getUrspruenglicherName(), bank.buchungstext(),
				bank.mandat(), bank.referenz(), bank.gegenIban(), buchung.getKategorieId(),
				buchung.getKategorieHerkunft());
	}

}
