package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.Set;
import java.util.UUID;

/**
 * Was eine Anfrage vom Haushalt des angemeldeten Nutzers braucht: die ID für die Trennung der Haushalte, die Währung
 * für Summen und die gebuchten Komponenten für den Zugriff auf die Fachmodule.
 */
record HaushaltStand(UUID id, Waehrung waehrung, Set<Komponente> komponenten) {

	HaushaltStand {
		komponenten = Set.copyOf(komponenten);
	}

}
