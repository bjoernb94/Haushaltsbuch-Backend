package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein Eintrag der Einmalkosten in der Antwort, wie in {@link VertragEinmalkostenAnfrage}. */
record VertragEinmalkostenAntwort(String bezeichnung, BigDecimal betrag, LocalDate faelligAm) {

	/** @param nachkommastellen die der Währung des Vertrags ({@link Geld#fuerAusgabe}) */
	static VertragEinmalkostenAntwort aus(VertragEinmalkosten einmalkosten, int nachkommastellen) {
		return new VertragEinmalkostenAntwort(einmalkosten.bezeichnung(),
				Geld.fuerAusgabe(einmalkosten.betrag(), nachkommastellen), einmalkosten.faelligAm());
	}

}
