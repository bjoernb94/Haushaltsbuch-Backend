package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import jakarta.validation.constraints.NotNull;

/**
 * Neue Währung des Haushalts aus der Einstellungsseite „Währung“ und die {@code version} aus {@link HaushaltAntwort}.
 *
 * @param waehrung ISO-Code der neuen Währung: Vorbelegung neuer Fachobjekte und Zielwährung der Summen; bestehende
 *        Fachobjekte behalten ihre (ADR 0030)
 * @param version die zuletzt gelesene Version des Haushalts
 */
record HaushaltWaehrungAenderung(
		@NotNull @ErlaubteWaehrung String waehrung,
		@NotNull Long version) {

}
