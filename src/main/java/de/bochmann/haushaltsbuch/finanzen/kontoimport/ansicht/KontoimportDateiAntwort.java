package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Eine Datei eines Imports. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Kontoimport“. */
public record KontoimportDateiAntwort(
		UUID id,
		String name,
		long groesse,
		@Nullable Dateiformat format,
		@Nullable Dateiergebnis ergebnis) {

	public static KontoimportDateiAntwort aus(KontoimportDatei datei) {
		return new KontoimportDateiAntwort(datei.getId(), datei.getName(), datei.getGroesse(), datei.getFormat(),
				datei.getErgebnis());
	}

}
