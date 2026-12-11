package de.bochmann.haushaltsbuch.shared.geld;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Das Speichern eines Fachobjekts mit der Währung {@code neu}, die bisher {@code bisher} war (ADR 0033): Wechselt die
 * Währung, passen sich alle Beträge des Objekts an die Nachkommastellen der neuen an, kaufmännisch gerundet und nicht
 * umgerechnet (aus 12,50&nbsp;EUR werden 13&nbsp;ISK). So scheitert das Speichern nicht an Beträgen, die in der alten
 * Währung gültig waren, auch nicht an automatisch angelegten. Ohne Wechsel bleibt jeder Betrag, wie er ist, und
 * {@link Nachkommastellen} lehnt zu viele Stellen ab.
 * <p>
 * Zentral für alle Module mit Beträgen: Die Entity bildet den Wechsel beim Setzen der Währung und gibt jeden Betrag
 * durch {@link #angepasst}, bevor die Aggregatregeln laufen.
 *
 * @param bisher die gespeicherte Währung; {@code null} bei einem neuen Objekt (kein Wechsel)
 */
public record Waehrungswechsel(@Nullable Waehrung bisher, Waehrung neu) {

	/** Ob die Währung wechselt; beim Anlegen nie. */
	public boolean gewechselt() {
		return bisher != null && bisher != neu;
	}

	/**
	 * Der Betrag für die neue Währung: bei einem Wechsel auf ihre Nachkommastellen gerundet, sonst unverändert.
	 * {@code null} bleibt {@code null}.
	 */
	public @Nullable BigDecimal angepasst(@Nullable BigDecimal wert) {
		if (wert == null || !gewechselt() || Geld.hatHoechstens(wert, neu.nachkommastellen())) {
			return wert;
		}
		return Geld.gerundet(wert, neu.nachkommastellen());
	}

}
