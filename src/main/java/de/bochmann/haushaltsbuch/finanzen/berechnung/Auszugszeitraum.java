package de.bochmann.haushaltsbuch.finanzen.berechnung;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Die Tage, die ein Kontoauszug abdeckt, beide eingeschlossen. Bei einer CSV von der ersten bis zur letzten Buchung
 * (KS-15), das ermittelt der Import.
 */
public record Auszugszeitraum(LocalDate von, LocalDate bis) {

	public Auszugszeitraum {
		Objects.requireNonNull(von, "von");
		Objects.requireNonNull(bis, "bis");
		if (bis.isBefore(von)) {
			throw new IllegalArgumentException("A statement period ends before it starts.");
		}
	}

}
