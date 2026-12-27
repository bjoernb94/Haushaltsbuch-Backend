package de.bochmann.haushaltsbuch.finanzen.buchung;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Ein Kontoauszug aus einem übernommenen Import, soweit die Berechnung ihn braucht ({@link Auszugsabfrage}); seine
 * Salden stehen in {@link Saldo}.
 *
 * @param id des Kontoauszugs
 * @param datei Name der Datei, zur Anzeige an Anfangsbestand und Ausgleich
 */
public record UebernommenerAuszug(UUID id, UUID bankkontoId, String datei, LocalDate von, LocalDate bis) {

	public UebernommenerAuszug {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(bankkontoId, "bankkontoId");
		Objects.requireNonNull(von, "von");
		Objects.requireNonNull(bis, "bis");
	}

}
