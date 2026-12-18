package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Die nächste bekannte Preisänderung eines Vertrags; siehe {@link Preisliste#naechsteAenderung}. */
public record Preisaenderung(LocalDate ab, BigDecimal betrag, Preisaenderungsart art) {

	/** Für die Antwort, mit den Nachkommastellen der Währung ({@link Geld#fuerAusgabe}). */
	public Preisaenderung fuerAusgabe(int nachkommastellen) {
		return new Preisaenderung(ab, Geld.fuerAusgabe(betrag, nachkommastellen), art);
	}
}
