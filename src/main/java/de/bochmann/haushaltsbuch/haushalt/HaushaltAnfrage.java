package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

/**
 * Schritt 2 der Registrierung: den Haushalt einrichten. Felder siehe {@code docs/api.md}, Abschnitt
 * „Haushalt einrichten“.
 */
record HaushaltAnfrage(
		@NotNull @ErlaubteWaehrung String waehrung,
		@NotEmpty Set<Komponente> komponenten) {

}
