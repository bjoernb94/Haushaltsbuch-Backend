package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.List;

/**
 * Der Haushalt des angemeldeten Nutzers, ganz: Jede Änderung eines Teils liefert ihn mit der neuen {@code version}
 * (ADR 0034).
 *
 * @param waehrung Vorbelegung neuer Fachobjekte und Zielwährung der Summen (ADR 0030)
 * @param komponenten die gebuchten Komponenten, sortiert; die SPA blendet danach die Fachbereiche ein
 * @param version Version des Haushalts, für Änderungen
 */
record HaushaltAntwort(Waehrung waehrung, List<Komponente> komponenten, long version) {

	static HaushaltAntwort aus(Haushalt haushalt) {
		return new HaushaltAntwort(haushalt.getWaehrung(), haushalt.getKomponenten().stream().sorted().toList(),
				haushalt.getVersion());
	}

}
