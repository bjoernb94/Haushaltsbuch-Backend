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
 * Buchungen und bekannte Kontostände der Bankkonten, die der Nutzer sehen darf ({@code finanzen.bankkonto.Bankkonten}),
 * für den Datenexport; Anfangsbestand und Ausgleich sind berechnet und fehlen. Je Buchung zwei Namen: der eigene und
 * der laut Bank.
 */
@Component
class BuchungExport implements Exportquelle {

	private static final Beschreibung BUCHUNGEN = new Beschreibung(
			"Buchungen deiner Bankkonten, Beträge mit Vorzeichen (Ausgaben negativ); herkunft: IMPORT (aus einem"
					+ " Kontoauszug) oder VON_HAND; name ist dein eigener Name, name_laut_bank der aus dem Kontoauszug",
			"bookings of your bank accounts, amounts signed (expenses negative); herkunft (origin): IMPORT (from a bank"
					+ " statement) or VON_HAND (entered by hand); name is your own name, name_laut_bank the one from the"
					+ " statement");

	private static final Beschreibung KONTOSTAENDE = new Beschreibung(
			"bekannte Kontostände, aus denen der Anfangsbestand berechnet wird, je Bankkonto einer am Ende des Tags"
					+ " datum; quelle: AUSZUG (Saldo eines Kontoauszugs) oder EINGABE (von dir eingegeben)",
			"known balances from which the opening balance is calculated, one per bank account at the end of the day"
					+ " datum (date); quelle (source): AUSZUG (balance of a statement) or EINGABE (entered by you)");

	private final Bankkonten bankkonten;

	private final BuchungRepository buchungen;

	private final BekannterKontostandRepository kontostaende;

	BuchungExport(Bankkonten bankkonten, BuchungRepository buchungen, BekannterKontostandRepository kontostaende) {
		this.bankkonten = bankkonten;
		this.buchungen = buchungen;
		this.kontostaende = kontostaende;
	}

	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		Map<UUID, Waehrung> waehrungen = bankkonten.sichtbare(nutzerId).stream()
				.collect(Collectors.toMap(Kontobezug::id, Kontobezug::waehrung));
		List<List<Object>> buchungszeilen = waehrungen.isEmpty() ? List.of()
				: buchungen.findFuerExport(waehrungen.keySet()).stream()
						.map(buchung -> zeile(buchung, waehrungen.get(buchung.getBankkontoId())))
						.toList();
		List<List<Object>> kontostandzeilen = waehrungen.isEmpty() ? List.of()
				: kontostaende.findByBankkontoIdInOrderByBankkontoId(waehrungen.keySet()).stream()
						.map(kontostand -> zeile(kontostand, waehrungen.get(kontostand.getBankkontoId())))
						.toList();
		return List.of(
				new Exportdatei("buchungen", BUCHUNGEN,
						List.of("id", "bankkonto_id", "datum", "betrag", "waehrung", "name", "name_laut_bank",
								"verwendungszweck", "herkunft", "angelegt_am", "geaendert_am"),
						buchungszeilen),
				new Exportdatei("bekannte_kontostaende", KONTOSTAENDE,
						List.of("bankkonto_id", "datum", "betrag", "waehrung", "quelle"),
						kontostandzeilen));
	}

	private static List<Object> zeile(Buchung buchung, Waehrung waehrung) {
		return Arrays.asList(buchung.getId(), buchung.getBankkontoId(), buchung.getDatum(),
				Geld.fuerAusgabe(buchung.getBetrag(), waehrung.nachkommastellen()), waehrung, buchung.getName(),
				buchung.getNameLautBank(), buchung.getVerwendungszweck(), buchung.getHerkunft(),
				buchung.getAngelegtAm(), buchung.getGeaendertAm());
	}

	private static List<Object> zeile(BekannterKontostand kontostand, Waehrung waehrung) {
		return Arrays.asList(kontostand.getBankkontoId(), kontostand.getDatum(),
				Geld.fuerAusgabe(kontostand.getBetrag(), waehrung.nachkommastellen()), waehrung,
				kontostand.getQuelle());
	}

}
