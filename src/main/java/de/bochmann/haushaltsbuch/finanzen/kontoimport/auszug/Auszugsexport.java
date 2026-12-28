package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Eine Zeile von {@link KontoauszugExport} ({@link KontoauszugRepository#findFuerExport}). */
record Auszugsexport(UUID id, UUID bankkontoId, UUID kontoimportId, String datei, LocalDate von, LocalDate bis,
		Instant uebernommenAm) {
}
