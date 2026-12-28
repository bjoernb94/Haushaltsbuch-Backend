package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.math.BigDecimal;

/**
 * Warum der Kontostand nach dem Import vom Auszug abweicht. Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Import-Vorschau“.
 */
public record AbweichungVomAuszugAntwort(BigDecimal betrag, int weitereVonHand) {

	static AbweichungVomAuszugAntwort aus(Vorschau.AbweichungVomAuszug abweichung, Waehrung waehrung) {
		return new AbweichungVomAuszugAntwort(Geld.fuerAusgabe(abweichung.betrag(), waehrung.nachkommastellen()),
				abweichung.weitereVonHand());
	}

}
