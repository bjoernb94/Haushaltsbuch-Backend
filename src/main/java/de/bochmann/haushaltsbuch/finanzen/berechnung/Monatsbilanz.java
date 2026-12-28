package de.bochmann.haushaltsbuch.finanzen.berechnung;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Objects;

/**
 * Was in einem abgedeckten Monat auf einem Konto gebucht ist ({@link Monatsabdeckung#bilanz}), in der Währung des
 * Kontos.
 *
 * @param einnahmen Summe der Buchungen über 0; {@code 0} ohne solche
 * @param ausgaben Summe der Buchungen unter 0 als positiver Betrag, wie „Ausgaben“ sie zeigt; {@code 0} ohne solche
 */
public record Monatsbilanz(YearMonth monat, BigDecimal einnahmen, BigDecimal ausgaben) {

	public Monatsbilanz {
		Objects.requireNonNull(monat, "monat");
		Objects.requireNonNull(einnahmen, "einnahmen");
		Objects.requireNonNull(ausgaben, "ausgaben");
	}

	/** Einnahmen minus Ausgaben, also die Summe aller Buchungen des Monats. */
	public BigDecimal veraenderung() {
		return einnahmen.subtract(ausgaben);
	}

}
