package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Art eines Bankkontos (KA-2); nur bei Girokonten gibt es keinen Zinssatz (KA-11). Jede Art hat ihre Grenze für den
 * Hinweis auf einen alten Auszug (FÜ-7).
 */
public enum Kontotyp {

	GIROKONTO(35),

	TAGESGELD(100),

	/** Festgeld bekommt nie einen Hinweis: Auszüge kommen selten, der Betrag ändert sich kaum. */
	FESTGELD(null),

	SPARKONTO(100);

	private final @Nullable Integer tageBisHinweis;

	Kontotyp(@Nullable Integer tageBisHinweis) {
		this.tageBisHinweis = tageBisHinweis;
	}

	/** Tagesgeld, Festgeld und Sparkonten; sie zählen als „Erspartes“ (FÜ-3). */
	public boolean erspartes() {
		return this != GIROKONTO;
	}

	/**
	 * Die Tage seit dem letzten Auszug, wenn sie die Grenze der Art überschreiten (FÜ-7): mehr als 35 bei Girokonten,
	 * mehr als 100 bei Tagesgeld und Sparkonten.
	 *
	 * @param stand der letzte Tag mit Auszug; ohne Auszug ({@code null}) gibt es keinen Hinweis
	 * @return {@code null} ohne Hinweis
	 */
	public @Nullable Integer tageOhneNeuenAuszug(@Nullable LocalDate stand, LocalDate heute) {
		if (stand == null || tageBisHinweis == null) {
			return null;
		}
		long tage = ChronoUnit.DAYS.between(stand, heute);
		return tage > tageBisHinweis ? Math.toIntExact(tage) : null;
	}

}
