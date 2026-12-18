package de.bochmann.haushaltsbuch.shared.geld;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Geldbetrag mit Währung, nur außerhalb eines Fachobjekts (ADR 0030): Summen über mehrere Fachobjekte und Beträge
 * einzelner Objekte in Übersichten und Listen. Innerhalb eines Objekts sind Beträge reine Zahlen ({@link Geld}), die
 * Währung steht einmal am Objekt.
 * <ul>
 *   <li><b>JSON:</b> {@code {"wert": "12.34", "waehrung": "EUR"}}; der Wert ist ein Dezimal-String (ADR 0037).
 *   Reiner Ausgabetyp, keine Eingabe und nicht gespeichert.</li>
 *   <li><b>Rechnen:</b> nur mit Beträgen derselben Währung; Summen über Objekte in verschiedenen Währungen rechnen
 *   in die Haushaltswährung um ({@code shared.wechselkurse}). Werte dürfen negativ und ungerundet sein
 *   (Zwischenergebnisse, ADR 0011).</li>
 * </ul>
 */
public record Betrag(BigDecimal wert, Waehrung waehrung) {

	/**
	 * Mit den Nachkommastellen der Währung ({@link Geld#fuerAusgabe}), damit gleiche Beträge gleich sind und die
	 * Antwort sie so zeigt.
	 */
	public Betrag {
		Objects.requireNonNull(wert, "wert");
		Objects.requireNonNull(waehrung, "waehrung");
		wert = Geld.fuerAusgabe(wert, waehrung.nachkommastellen());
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

	/** Ein ungerundetes Zwischenergebnis kaufmännisch auf die Stellen der Währung gerundet ({@link Geld#gerundet}). */
	public Betrag gerundet() {
		return new Betrag(Geld.gerundet(wert, waehrung.nachkommastellen()), waehrung);
	}

}
