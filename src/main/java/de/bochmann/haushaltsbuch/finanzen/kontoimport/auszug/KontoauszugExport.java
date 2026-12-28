package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Die übernommenen Kontoauszüge der Bankkonten, die der Nutzer sehen darf ({@code finanzen.bankkonto.Bankkonten}), für
 * den Datenexport: Datei und Zeitraum. Ihre Salden und die Zuordnung der Buchungen exportiert
 * {@code finanzen.buchung}; offene Importe verfallen nach Tagen und fehlen.
 */
@Component
class KontoauszugExport implements Exportquelle {

	private static final Beschreibung BESCHREIBUNG = new Beschreibung(
			"deine importierten Kontoauszüge mit Dateiname und Zeitraum (von, bis), je Import (kontoimport_id) mit dem"
					+ " Zeitpunkt, an dem du ihn übernommen hast (uebernommen_am); die Datei selbst ist nach dem Import"
					+ " gelöscht",
			"your imported bank statements with file name (datei) and period (von, bis: from, to), per import"
					+ " (kontoimport_id) with the time you confirmed it (uebernommen_am); the file itself is deleted after"
					+ " the import");

	private final Bankkonten bankkonten;

	private final KontoauszugRepository repository;

	KontoauszugExport(Bankkonten bankkonten, KontoauszugRepository repository) {
		this.bankkonten = bankkonten;
		this.repository = repository;
	}

	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		Set<UUID> konten = bankkonten.sichtbare(nutzerId).stream().map(Kontobezug::id).collect(Collectors.toSet());
		List<List<Object>> zeilen = konten.isEmpty() ? List.of()
				: repository.findFuerExport(konten, Importzustand.UEBERNOMMEN).stream()
						.map(auszug -> Arrays.<Object>asList(auszug.id(), auszug.bankkontoId(), auszug.kontoimportId(),
								auszug.datei(), auszug.von(), auszug.bis(), auszug.uebernommenAm()))
						.toList();
		return List.of(new Exportdatei("kontoauszuege", BESCHREIBUNG,
				List.of("id", "bankkonto_id", "kontoimport_id", "datei", "von", "bis", "uebernommen_am"), zeilen));
	}

}
