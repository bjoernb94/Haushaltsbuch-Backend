package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

/**
 * Schritt 2 der Registrierung: den Haushalt einrichten.
 *
 * @param waehrung ISO-Code der Währung des Haushalts: Vorbelegung neuer Fachobjekte und Zielwährung der Summen
 *        (ADR 0030)
 * @param komponenten die gebuchten Komponenten, die Checkboxen des Formulars
 */
record HaushaltAnfrage(
		@NotNull @ErlaubteWaehrung String waehrung,
		@NotEmpty Set<Komponente> komponenten) {

}
