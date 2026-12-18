package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein Punkt im Preisverlauf für das Diagramm; siehe {@link Preisberechnung#preisverlauf}. */
public record Preispunkt(LocalDate ab, BigDecimal betrag, Preispunktart art) {

	/** Für die Antwort, mit den Nachkommastellen der Währung ({@link Geld#fuerAusgabe}). */
	public Preispunkt fuerAusgabe(int nachkommastellen) {
		return new Preispunkt(ab, Geld.fuerAusgabe(betrag, nachkommastellen), art);
	}
}
