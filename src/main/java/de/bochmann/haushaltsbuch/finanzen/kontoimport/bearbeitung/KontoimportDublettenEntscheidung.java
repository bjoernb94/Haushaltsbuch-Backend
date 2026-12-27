package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Die Auswahl für eine einzelne Dublette in {@link KontoimportDateiEntscheidung}. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Entscheidungen speichern“.
 */
record KontoimportDublettenEntscheidung(
		@NotNull @PositiveOrZero Integer position,
		@NotNull Dublettenauswahl auswahl) {
}
