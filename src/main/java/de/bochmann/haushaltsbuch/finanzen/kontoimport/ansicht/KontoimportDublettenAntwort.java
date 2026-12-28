package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.List;
import java.util.UUID;

/**
 * Die einzelnen Dubletten einer Datei, die die SPA erst beim Aufklappen lädt. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Dubletten einer Datei“.
 */
public record KontoimportDublettenAntwort(UUID dateiId, String name, List<DubletteAntwort> dubletten) {

	public KontoimportDublettenAntwort {
		dubletten = List.copyOf(dubletten);
	}

	/** @param dateien in der Reihenfolge, mit der die Vorschau gerechnet hat */
	static KontoimportDublettenAntwort aus(int stelle, List<KontoimportDatei> dateien,
			List<Vorschau.Dateidubletten> dubletten, Waehrung waehrung) {
		KontoimportDatei datei = dateien.get(stelle);
		return new KontoimportDublettenAntwort(datei.getId(), datei.getName(), dubletten.stream()
				.filter(eintrag -> eintrag.datei() == stelle)
				.flatMap(eintrag -> eintrag.eintraege().stream())
				.map(dublette -> DubletteAntwort.aus(dublette, dateien, waehrung))
				.toList());
	}

}
