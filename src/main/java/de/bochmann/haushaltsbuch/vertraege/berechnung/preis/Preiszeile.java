package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Eintrag der {@link Preisliste} mit seiner {@link Preiszeilenart}, siehe {@link Preisberechnung#preiszeilen}.
 *
 * @param gueltigAb wie {@link Preis#gueltigAb()}
 * @param automatisch eine beim Speichern angelegte Stufe der Preissteigerung ({@link Preisherkunft#AUTOMATISCH})
 */
public record Preiszeile(LocalDate gueltigAb, BigDecimal betrag, Preiszeilenart art, boolean automatisch) {

	/** Für die Antwort, mit den Nachkommastellen der Währung ({@link Geld#fuerAusgabe}). */
	public Preiszeile fuerAusgabe(int nachkommastellen) {
		return new Preiszeile(gueltigAb, Geld.fuerAusgabe(betrag, nachkommastellen), art, automatisch);
	}

	/** Eine eingetragene Zeile. */
	public Preiszeile(LocalDate gueltigAb, BigDecimal betrag, Preiszeilenart art) {
		this(gueltigAb, betrag, art, false);
	}

}
