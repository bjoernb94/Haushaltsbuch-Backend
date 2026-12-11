package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

/**
 * Der Haushalt des angemeldeten Nutzers. Die gebuchten Komponenten liefert {@code GET /api/nutzer/ich/komponenten}.
 *
 * @param waehrung Vorbelegung neuer Fachobjekte und Zielwährung der Summen (ADR 0030)
 * @param version Version des Haushalts, für Änderungen
 */
record HaushaltAntwort(Waehrung waehrung, long version) {

	static HaushaltAntwort aus(Haushalt haushalt) {
		return new HaushaltAntwort(haushalt.getWaehrung(), haushalt.getVersion());
	}

}
