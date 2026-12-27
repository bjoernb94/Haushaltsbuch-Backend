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
 * Buchungen, ihre Kontoauszüge und die Salden der Bankkonten, die der Nutzer sehen darf
 * ({@code finanzen.bankkonto.Bankkonten}), für den Datenexport; Anfangsbestand und Ausgleich sind berechnet und fehlen.
 * Je Buchung zwei Namen: der eigene und der laut Bank. Die Auszüge selbst exportiert {@code finanzen.kontoimport}.
 */
@Component
class BuchungExport implements Exportquelle {

	private static final Beschreibung BUCHUNGEN = new Beschreibung(
			"Buchungen deiner Bankkonten, Beträge mit Vorzeichen (Ausgaben negativ); herkunft: IMPORT (aus einem"
					+ " Kontoauszug) oder VON_HAND; name ist dein eigener Name, name_laut_bank der aus dem Kontoauszug;"
					+ " urspruengliches_datum und urspruenglicher_verwendungszweck hatte eine Buchung von Hand, bevor sie"
					+ " beim Import mit einer aus dem Kontoauszug zusammengeführt wurde",
			"bookings of your bank accounts, amounts signed (expenses negative); herkunft (origin): IMPORT (from a bank"
					+ " statement) or VON_HAND (entered by hand); name is your own name, name_laut_bank the one from the"
					+ " statement; urspruengliches_datum and urspruenglicher_verwendungszweck (original date and purpose) are"
					+ " those of a booking entered by hand before an import merged it with one from a statement");

	private static final Beschreibung ZUORDNUNGEN = new Beschreibung(
			"in welchen Kontoauszügen (kontoauszuege.csv) eine Buchung steht, auch mehreren",
			"which bank statements (kontoauszuege.csv) a booking appears in, possibly several");

	private static final Beschreibung SALDEN = new Beschreibung(
			"Salden, aus denen Anfangsbestand und Kontostand berechnet werden, jeder am Ende des Tags datum;"
					+ " art: ANFANGSSALDO oder ENDSALDO des Kontoauszugs kontoauszug_id, leer ohne Kontoauszug (dein"
					+ " Kontostand vor der ersten Buchung); quelle: AUSZUG (aus dem Kontoauszug) oder EINGABE (von dir"
					+ " eingegeben)",
			"balances from which the opening balance and the account balance are calculated, each at the end of the"
					+ " day datum (date); art (kind): ANFANGSSALDO (opening) or ENDSALDO (closing) balance of the"
					+ " statement kontoauszug_id, empty without a statement (your balance before the first booking);"
					+ " quelle (source): AUSZUG (from the statement) or EINGABE (entered by you)");

	private final Bankkonten bankkonten;

	private final BuchungRepository buchungen;

	private final SaldoRepository salden;

	BuchungExport(Bankkonten bankkonten, BuchungRepository buchungen, SaldoRepository salden) {
		this.bankkonten = bankkonten;
		this.buchungen = buchungen;
		this.salden = salden;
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
		List<List<Object>> saldenzeilen = waehrungen.isEmpty() ? List.of()
				: salden.findByBankkontoIdInOrderByBankkontoIdAscDatumAscIdAsc(waehrungen.keySet()).stream()
						.map(saldo -> zeile(saldo, waehrungen.get(saldo.getBankkontoId())))
						.toList();
		return List.of(
				new Exportdatei("buchungen", BUCHUNGEN,
						List.of("id", "bankkonto_id", "datum", "betrag", "waehrung", "name", "name_laut_bank",
								"verwendungszweck", "herkunft", "angelegt_am", "geaendert_am", "urspruengliches_datum",
								"urspruenglicher_verwendungszweck"),
						buchungszeilen),
				new Exportdatei("buchungen_kontoauszuege", ZUORDNUNGEN, List.of("buchung_id", "kontoauszug_id"),
						zuordnungen),
				new Exportdatei("salden", SALDEN,
						List.of("bankkonto_id", "kontoauszug_id", "art", "datum", "betrag", "waehrung", "quelle"),
						saldenzeilen));
	}

	private static List<Object> zeile(Buchung buchung, Waehrung waehrung) {
		return Arrays.asList(buchung.getId(), buchung.getBankkontoId(), buchung.getDatum(),
				Geld.fuerAusgabe(buchung.getBetrag(), waehrung.nachkommastellen()), waehrung, buchung.getName(),
				buchung.getNameLautBank(), buchung.getVerwendungszweck(), buchung.getHerkunft(),
				buchung.getAngelegtAm(), buchung.getGeaendertAm(), buchung.getUrspruenglichesDatum(),
				buchung.getUrspruenglicherVerwendungszweck());
	}

	private static List<Object> zeile(Saldo saldo, Waehrung waehrung) {
		return Arrays.asList(saldo.getBankkontoId(), saldo.getKontoauszugId(), saldo.getArt(), saldo.getDatum(),
				Geld.fuerAusgabe(saldo.getBetrag(), waehrung.nachkommastellen()), waehrung, saldo.getQuelle());
	}

}
