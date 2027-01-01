package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Das Ergebnis der Übernahme eines Imports; Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Import
 * übernehmen“.
 */
public record KontoimportUebernahmeAntwort(
		@Nullable UUID id,
		UUID bankkontoId,
		int buchungen,
		int vervollstaendigteBuchungen,
		int ausgelassen,
		int nurDubletten) {
}
