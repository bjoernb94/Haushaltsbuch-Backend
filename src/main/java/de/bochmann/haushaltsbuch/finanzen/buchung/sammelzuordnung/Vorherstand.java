package de.bochmann.haushaltsbuch.finanzen.buchung.sammelzuordnung;

import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kategorieherkunft;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Kategorie und Herkunft einer Buchung vor einem gemeinsamen Zuordnen, als Zeile in
 * {@code buchung_sammelzuordnung_vorher}; ohne Kategorie war sie offen.
 */
@Embeddable
record Vorherstand(
		@Column(name = "buchung_id", nullable = false)
		UUID buchungId,
		@Column(name = "kategorie_id")
		@Nullable UUID kategorieId,
		@Enumerated(EnumType.STRING)
		@Column(name = "kategorie_herkunft", length = 40)
		@Nullable Kategorieherkunft kategorieHerkunft) {

	Vorherstand {
		Objects.requireNonNull(buchungId, "buchungId");
		if ((kategorieId == null) != (kategorieHerkunft == null)) {
			throw new IllegalArgumentException("Category and origin of booking %s go together.".formatted(buchungId));
		}
	}

	static Vorherstand von(Buchung buchung) {
		return new Vorherstand(buchung.getId(), buchung.getKategorieId(), buchung.getKategorieHerkunft());
	}

}
