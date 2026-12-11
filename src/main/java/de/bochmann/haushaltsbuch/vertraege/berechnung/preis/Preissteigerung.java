package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Regel, nach der ein Vertrag regelmäßig teurer wird, z.&nbsp;B. jährlich um 2,5&nbsp;%. Daraus rechnet
 * {@link Preisprognose}.
 *
 * @param prozent nur bei {@link Steigerungsart#PROZENT}
 * @param betrag nur bei {@link Steigerungsart#BETRAG}
 * @param naechsteAm Anker im Rhythmus wie {@code beginn} für die Abbuchungen; darf in der Vergangenheit liegen
 */
public record Preissteigerung(
		Steigerungsart art,
		@Nullable BigDecimal prozent,
		@Nullable BigDecimal betrag,
		Erhoehungsrhythmus rhythmus,
		LocalDate naechsteAm) {

	public Preissteigerung {
		betrag = Geld.normiert(betrag);
	}

	/**
	 * Der Preis nach einer Erhöhung, kaufmännisch gerundet: Ein prognostizierter Preis entsteht wie ein abgebuchter,
	 * die nächste Erhöhung rechnet mit dem gerundeten weiter (ADR 0011).
	 */
	public BigDecimal erhoeht(BigDecimal preis) {
		return switch (art) {
			case PROZENT -> Geld.mal(preis, BigDecimal.ONE.add(prozent.movePointLeft(2)));
			case BETRAG -> preis.add(betrag);
		};
	}

}
