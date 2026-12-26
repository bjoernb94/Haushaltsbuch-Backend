package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoimport;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;

import java.util.List;
import java.util.UUID;

/**
 * Ein Import mit Zustand, Fortschritt und Dateien. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Kontoimport“. Ohne {@code version}: Kein Endpunkt prüft sie, und der Job ändert sie beim Lesen laufend.
 */
public record KontoimportAntwort(
		UUID id,
		UUID bankkontoId,
		Importzustand zustand,
		int dateienGelesen,
		int dateienGesamt,
		List<KontoimportDateiAntwort> dateien) {

	public KontoimportAntwort {
		dateien = List.copyOf(dateien);
	}

	public static KontoimportAntwort aus(Kontoimport kontoimport, List<KontoimportDatei> dateien) {
		int gelesen = (int) dateien.stream().filter(datei -> datei.getErgebnis() != null).count();
		return new KontoimportAntwort(kontoimport.getId(), kontoimport.getBankkontoId(), kontoimport.getZustand(),
				gelesen, dateien.size(), dateien.stream().map(KontoimportDateiAntwort::aus).toList());
	}

}
