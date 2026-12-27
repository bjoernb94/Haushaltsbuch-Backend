package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.util.Objects;
import java.util.UUID;

/**
 * Die Auswahl für eine einzelne Dublette, als Zeile in {@code kontoimport_einzelauswahl}: die Buchung an
 * {@code position} der Datei, gezählt wie in ihrem Auszug ab 0.
 */
@Embeddable
public record Einzelauswahl(
		@Column(name = "kontoimport_datei_id", nullable = false)
		UUID dateiId,
		@Column(name = "position", nullable = false)
		int position,
		@Enumerated(EnumType.STRING)
		@Column(name = "auswahl", nullable = false, length = 40)
		Dublettenauswahl auswahl) {

	public Einzelauswahl {
		Objects.requireNonNull(dateiId, "dateiId");
		Objects.requireNonNull(auswahl, "auswahl");
		if (position < 0) {
			throw new IllegalArgumentException("position must not be negative: " + position);
		}
	}

}
