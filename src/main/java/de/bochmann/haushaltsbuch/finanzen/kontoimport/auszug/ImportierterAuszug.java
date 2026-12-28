package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Ein Kontoauszug eines übernommenen Imports für die Liste „Importe“ (IL-1, {@link Kontoauszuege#importierte}).
 *
 * @param id des Kontoauszugs
 * @param datei Name der Datei
 */
public record ImportierterAuszug(UUID id, UUID kontoimportId, String datei, LocalDate von, LocalDate bis) {
}
