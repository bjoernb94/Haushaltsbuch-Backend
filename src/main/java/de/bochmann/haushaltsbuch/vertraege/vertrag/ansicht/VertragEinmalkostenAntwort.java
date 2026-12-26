package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.vertraege.vertrag.VertragEinmalkosten;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein Eintrag der Einmalkosten in der Antwort, wie in {@link VertragEinmalkostenAnfrage}. */
public record VertragEinmalkostenAntwort(String bezeichnung, BigDecimal betrag, LocalDate faelligAm) {

	/** @param nachkommastellen die der Währung des Vertrags ({@link Geld#fuerAusgabe}) */
	static VertragEinmalkostenAntwort aus(VertragEinmalkosten einmalkosten, int nachkommastellen) {
		return new VertragEinmalkostenAntwort(einmalkosten.bezeichnung(),
				Geld.fuerAusgabe(einmalkosten.betrag(), nachkommastellen), einmalkosten.faelligAm());
	}

}
