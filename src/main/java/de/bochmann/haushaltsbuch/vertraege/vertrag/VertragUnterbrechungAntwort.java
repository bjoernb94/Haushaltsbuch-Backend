package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechungsart;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Eine Unterbrechung in der Antwort; Bedeutung siehe {@code docs/api/vertraege.md}, Abschnitte „Wieder aufnehmen“ und
 * „Vertrag ändern“.
 */
record VertragUnterbrechungAntwort(UUID id, LocalDate von, LocalDate bis, Unterbrechungsart art) {

	static VertragUnterbrechungAntwort aus(VertragUnterbrechung unterbrechung) {
		return new VertragUnterbrechungAntwort(unterbrechung.id(), unterbrechung.von(), unterbrechung.bis(),
				unterbrechung.art());
	}

}
