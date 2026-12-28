package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;

import java.util.UUID;

/**
 * Eine Datei in einem Jahr unter „Gelesene Dateien“. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Import-Vorschau“.
 */
public record JahresdateiAntwort(UUID id, String name, int buchungen, Dateiergebnis ergebnis) {

	static JahresdateiAntwort aus(Vorschau.Jahresdatei eintrag, KontoimportDatei datei) {
		return new JahresdateiAntwort(datei.getId(), datei.getName(), eintrag.buchungen(), eintrag.ergebnis());
	}

}
