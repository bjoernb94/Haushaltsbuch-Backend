package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import java.util.UUID;

/**
 * Das Ergebnis der Übernahme eines Imports; Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Import
 * übernehmen“.
 */
public record KontoimportUebernahmeAntwort(
		UUID id,
		UUID bankkontoId,
		int buchungen,
		int ausgelassen,
		int nurDubletten) {
}
