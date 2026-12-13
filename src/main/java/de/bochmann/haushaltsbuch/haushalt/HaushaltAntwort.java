package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.List;

/**
 * Der Haushalt des angemeldeten Nutzers, ganz: Jede Änderung eines Teils liefert ihn mit der neuen {@code version}
 * (ADR 0034). Bedeutung der Felder: {@code docs/api.md}, Abschnitt „Haushalt“.
 */
record HaushaltAntwort(Waehrung waehrung, List<Komponente> komponenten, long version) {

	static HaushaltAntwort aus(Haushalt haushalt) {
		return new HaushaltAntwort(haushalt.getWaehrung(), haushalt.getKomponenten().stream().sorted().toList(),
				haushalt.getVersion());
	}

}
