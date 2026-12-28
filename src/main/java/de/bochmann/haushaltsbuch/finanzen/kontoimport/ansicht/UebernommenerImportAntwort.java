package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Ein Eintrag der Liste „Importe“ eines Kontos (IL-1). Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Importe auflisten“.
 */
record UebernommenerImportAntwort(
		UUID id,
		Instant uebernommenAm,
		@Nullable String dateiname,
		int dateien,
		long buchungen,
		LocalDate von,
		LocalDate bis) {
}
