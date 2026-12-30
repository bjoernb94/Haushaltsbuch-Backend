package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Eintrag der Preiszeilen für die Anzeige: ein gespeicherter Preis oder eine seit dem letzten Speichern fällige
 * Stufe; siehe {@link Preisberechnung#anzeigezeilen}.
 *
 * @param art wie der Eintrag zum {@link Preisberechnung#aktuellerPreis aktuellen Preis} steht;
 *        {@link Preiszeilenart#AKTUELL} ist genau der Eintrag des aktuellen Preises, auch eine errechnete Stufe
 * @param automatisch eine beim Speichern angelegte Stufe der Preissteigerung ({@link Preisherkunft#AUTOMATISCH})
 * @param errechnet eine seit dem letzten Speichern fällige, noch nicht gespeicherte Stufe
 *        ({@link Preisherkunft#ERRECHNET})
 */
public record Anzeigezeile(LocalDate ab, BigDecimal betrag, Preiszeilenart art, boolean automatisch,
		boolean errechnet) {

	static Anzeigezeile aus(Preis preis, Preiszeilenart art) {
		return new Anzeigezeile(preis.gueltigAb(), preis.betrag(), art, preis.herkunft() == Preisherkunft.AUTOMATISCH,
				preis.herkunft() == Preisherkunft.ERRECHNET);
	}

	/** Für die Antwort, mit den Nachkommastellen der Währung ({@link Geld#fuerAusgabe}). */
	public Anzeigezeile fuerAusgabe(int nachkommastellen) {
		return new Anzeigezeile(ab, Geld.fuerAusgabe(betrag, nachkommastellen), art, automatisch, errechnet);
	}

}
