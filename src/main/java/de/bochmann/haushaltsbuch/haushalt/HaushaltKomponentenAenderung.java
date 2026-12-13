package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

/**
 * Neue Auswahl der Einstellungsseite „Komponenten“ und die {@code version} aus {@link HaushaltAntwort}; Felder siehe
 * {@code docs/api.md}, Abschnitt „Haushalt“.
 */
record HaushaltKomponentenAenderung(
		@NotEmpty Set<Komponente> komponenten,
		@NotNull Long version) {

}
