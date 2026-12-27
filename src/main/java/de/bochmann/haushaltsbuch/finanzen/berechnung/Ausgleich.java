package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Ein berechneter Ausgleich (KS-5, KS-13, KS-16): hält den Kontostand richtig, wo Buchungen fehlen. Wird nicht
 * gespeichert (ADR 0045) und zählt weder als Einnahme noch als Ausgabe (KS-7).
 *
 * @param datum der letzte fehlende Tag; ohne fehlenden Zeitraum siehe {@link Kontoberechnung}
 * @param betrag mit Vorzeichen, in der Währung des Kontos
 */
public record Ausgleich(LocalDate datum, BigDecimal betrag, Herleitung herleitung) {

	public Ausgleich {
		Objects.requireNonNull(datum, "datum");
		Objects.requireNonNull(herleitung, "herleitung");
		betrag = Geld.normiert(Objects.requireNonNull(betrag, "betrag"));
	}

}
