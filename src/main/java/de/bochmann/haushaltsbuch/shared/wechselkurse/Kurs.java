package de.bochmann.haushaltsbuch.shared.wechselkurse;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Wechselkurs: Eine Einheit der Quellwährung sind {@code wert} Einheiten der Zielwährung, ungerundet.
 *
 * @param datum Tag des EZB-Referenzkurses, der verwendet wurde; liegt vor dem angefragten Tag, wenn es an diesem keinen
 *        gab (Wochenende, Feiertag, Zukunft). Bei Kreuzkursen der ältere der beiden Kurse.
 * @param wert Faktor von der Quell- in die Zielwährung
 */
public record Kurs(LocalDate datum, BigDecimal wert) {

	/** Der Betrag in der Zielwährung, ungerundet; gerundet wird erst die Summe bzw. die Ausgabe (ADR 0011). */
	public BigDecimal umgerechnet(BigDecimal betrag) {
		return betrag.multiply(wert);
	}

}
