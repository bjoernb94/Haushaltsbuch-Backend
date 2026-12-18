package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein prognostizierter Preis, siehe {@link Preisprognose}. */
public record Prognosepreis(LocalDate ab, BigDecimal betrag) {

	/** Für die Antwort, mit den Nachkommastellen der Währung ({@link Geld#fuerAusgabe}). */
	public Prognosepreis fuerAusgabe(int nachkommastellen) {
		return new Prognosepreis(ab, Geld.fuerAusgabe(betrag, nachkommastellen));
	}
}
