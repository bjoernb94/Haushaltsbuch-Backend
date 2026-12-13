package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import jakarta.validation.constraints.NotNull;

/**
 * Neue Währung des Haushalts aus der Einstellungsseite „Währung“ und die {@code version} aus {@link HaushaltAntwort};
 * Felder siehe {@code docs/api.md}, Abschnitt „Haushalt“.
 */
record HaushaltWaehrungAenderung(
		@NotNull @ErlaubteWaehrung String waehrung,
		@NotNull Long version) {

}
