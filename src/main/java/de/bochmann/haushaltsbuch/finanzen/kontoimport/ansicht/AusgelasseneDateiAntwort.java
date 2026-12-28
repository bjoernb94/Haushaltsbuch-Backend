package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Eine Datei, die nicht gelesen wurde (PR-2). Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Import-Vorschau“.
 */
public record AusgelasseneDateiAntwort(
		UUID id,
		String name,
		Dateiergebnis grund,
		@Nullable LocalDate fehltVon,
		@Nullable LocalDate fehltBis) {

	static AusgelasseneDateiAntwort aus(Vorschau.Ausgelassen ausgelassen, KontoimportDatei datei) {
		return new AusgelasseneDateiAntwort(datei.getId(), datei.getName(), ausgelassen.grund(), ausgelassen.fehltVon(),
				ausgelassen.fehltBis());
	}

}
