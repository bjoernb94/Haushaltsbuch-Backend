package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * Was in einem Monat auf einem Konto gebucht ist ({@link #aus}), in der Währung des Kontos (KO-8, FÜ-3).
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

	/**
	 * Einnahmen und Ausgaben eines Monats aus den gespeicherten Buchungen, aus Auszügen und von Hand, bis heute; ob
	 * die Auszüge den Monat ganz enthalten, spielt keine Rolle. Anfangsbestand und Ausgleich sind keine Buchungen und
	 * zählen nicht.
	 */
	public static Monatsbilanz aus(List<Kontobuchung> buchungen, YearMonth monat) {
		BigDecimal einnahmen = Geld.NULL;
		BigDecimal ausgaben = Geld.NULL;
		for (Kontobuchung buchung : buchungen) {
			if (!YearMonth.from(buchung.datum()).equals(monat)) {
				continue;
			}
			if (buchung.betrag().signum() > 0) {
				einnahmen = einnahmen.add(buchung.betrag());
			}
			else {
				ausgaben = ausgaben.subtract(buchung.betrag());
			}
		}
		return new Monatsbilanz(monat, Geld.normiert(einnahmen), Geld.normiert(ausgaben));
	}

	/** Einnahmen minus Ausgaben, also die Summe aller Buchungen des Monats. */
	public BigDecimal veraenderung() {
		return einnahmen.subtract(ausgaben);
	}

}
