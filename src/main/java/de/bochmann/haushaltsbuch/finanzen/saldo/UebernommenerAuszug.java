package de.bochmann.haushaltsbuch.finanzen.saldo;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Ein Kontoauszug aus einem übernommenen Import, soweit die Berechnung ihn braucht ({@link Auszugsabfrage}); seine
 * Salden stehen in {@link Saldo}.
 *
 * @param id des Kontoauszugs
 * @param datei Name der Datei, zur Anzeige an Anfangsbestand und Ausgleich
 * @param format der Datei; {@code null} nur, wenn es nicht gespeichert ist
 */
public record UebernommenerAuszug(UUID id, UUID bankkontoId, String datei, LocalDate von, LocalDate bis,
		@Nullable Dateiformat format) {

	public UebernommenerAuszug {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(bankkontoId, "bankkontoId");
		Objects.requireNonNull(von, "von");
		Objects.requireNonNull(bis, "bis");
	}

	/** Ob der Zeitraum aus den Buchungen einer CSV stammt (KS-15). */
	public boolean csv() {
		return format == Dateiformat.CSV;
	}

}
