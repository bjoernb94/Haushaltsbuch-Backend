package de.bochmann.haushaltsbuch.finanzen.saldo;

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
 * Die Salden der Bankkonten, die der Nutzer sehen darf ({@code finanzen.bankkonto.Bankkonten}), für den Datenexport;
 * Anfangsbestand und Ausgleich sind daraus berechnet und fehlen.
 */
@Component
class SaldoExport implements Exportquelle {

	private static final Beschreibung BESCHREIBUNG = new Beschreibung(
			"Salden, aus denen Anfangsbestand und Kontostand berechnet werden, jeder am Ende des Tags datum;"
					+ " art: ANFANGSSALDO oder ENDSALDO des Kontoauszugs kontoauszug_id, leer ohne Kontoauszug (dein"
					+ " Kontostand vor der ersten Buchung); quelle: AUSZUG (aus dem Kontoauszug) oder EINGABE (von dir"
					+ " eingegeben)",
			"balances from which the opening balance and the account balance are calculated, each at the end of the"
					+ " day datum (date); art (kind): ANFANGSSALDO (opening) or ENDSALDO (closing) balance of the"
					+ " statement kontoauszug_id, empty without a statement (your balance before the first booking);"
					+ " quelle (source): AUSZUG (from the statement) or EINGABE (entered by you)");

	private final Bankkonten bankkonten;

	private final SaldoRepository repository;

	SaldoExport(Bankkonten bankkonten, SaldoRepository repository) {
		this.bankkonten = bankkonten;
		this.repository = repository;
	}

	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		Map<UUID, Waehrung> waehrungen = bankkonten.sichtbare(nutzerId).stream()
				.collect(Collectors.toMap(Kontobezug::id, Kontobezug::waehrung));
		List<List<Object>> zeilen = waehrungen.isEmpty() ? List.of()
				: repository.findByBankkontoIdInOrderByBankkontoIdAscDatumAscIdAsc(waehrungen.keySet()).stream()
						.map(saldo -> zeile(saldo, waehrungen.get(saldo.getBankkontoId())))
						.toList();
		return List.of(new Exportdatei("salden", BESCHREIBUNG,
				List.of("bankkonto_id", "kontoauszug_id", "art", "datum", "betrag", "waehrung", "quelle"), zeilen));
	}

	private static List<Object> zeile(Saldo saldo, Waehrung waehrung) {
		return Arrays.asList(saldo.getBankkontoId(), saldo.getKontoauszugId(), saldo.getArt(), saldo.getDatum(),
				Geld.fuerAusgabe(saldo.getBetrag(), waehrung.nachkommastellen()), waehrung, saldo.getQuelle());
	}

}
