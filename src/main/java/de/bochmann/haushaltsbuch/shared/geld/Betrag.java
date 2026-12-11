package de.bochmann.haushaltsbuch.shared.geld;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Geldbetrag mit Währung, nur außerhalb eines Fachobjekts (ADR 0030): Summen über mehrere Fachobjekte und Beträge
 * einzelner Objekte in Übersichten und Listen. Innerhalb eines Objekts sind Beträge reine Zahlen ({@link Geld}), die
 * Währung steht einmal am Objekt.
 * <ul>
 *   <li><b>JSON:</b> {@code {"wert": 12.34, "waehrung": "EUR"}}; der Wert ist eine Zahl. Reiner Ausgabetyp, keine
 *   Eingabe und nicht gespeichert.</li>
 *   <li><b>Rechnen:</b> nur mit Beträgen derselben Währung; Summen gruppieren nach Währung (Umrechnung in die
 *   Haushaltswährung mit Issue #30). Werte dürfen negativ und ungerundet sein (Zwischenergebnisse, ADR 0011).</li>
 * </ul>
 */
public record Betrag(BigDecimal wert, Waehrung waehrung) {

	/** Ergänzt fehlende Nachkommastellen ({@link Geld#normiert}), damit gleiche Beträge gleich sind. */
	public Betrag {
		Objects.requireNonNull(wert, "wert");
		Objects.requireNonNull(waehrung, "waehrung");
		wert = Geld.normiert(wert);
	}

	public static Betrag nullIn(Waehrung waehrung) {
		return new Betrag(BigDecimal.ZERO, waehrung);
	}

	public Betrag plus(Betrag anderer) {
		if (waehrung != anderer.waehrung) {
			throw new IllegalArgumentException("Beträge in %s und %s lassen sich nicht verrechnen."
					.formatted(waehrung, anderer.waehrung));
		}
		return new Betrag(wert.add(anderer.wert), waehrung);
	}

	/** Ein ungerundetes Zwischenergebnis kaufmännisch gerundet ({@link Geld#gerundet}). */
	public Betrag gerundet() {
		return new Betrag(Geld.gerundet(wert), waehrung);
	}

}
