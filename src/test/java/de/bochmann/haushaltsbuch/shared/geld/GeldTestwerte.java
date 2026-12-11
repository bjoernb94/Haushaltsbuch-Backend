package de.bochmann.haushaltsbuch.shared.geld;

import java.math.BigDecimal;

/** Geldwerte und Beträge für Tests, mit den Nachkommastellen wie aus der Berechnung ({@link Geld#normiert}). */
public final class GeldTestwerte {

	private GeldTestwerte() {
	}

	/** Z.&nbsp;B. {@code geld("9.99")}; {@code geld("10")} ist {@code 10.00}. */
	public static BigDecimal geld(String wert) {
		return Geld.normiert(new BigDecimal(wert));
	}

	/** Ein {@link Betrag} in EUR, z.&nbsp;B. für Summen der Übersicht. */
	public static Betrag euro(String wert) {
		return new Betrag(geld(wert), Waehrung.EUR);
	}

}
