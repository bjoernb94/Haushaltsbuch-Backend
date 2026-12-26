package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import de.bochmann.haushaltsbuch.vertraege.vertrag.VertragPreissteigerung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Die Regel der Preissteigerung in der Antwort, wie in {@link VertragPreissteigerungAnfrage}. */
public record VertragPreissteigerungAntwort(
		Steigerungsart art,
		@Nullable BigDecimal prozent,
		@Nullable BigDecimal betrag,
		Erhoehungsrhythmus rhythmus,
		LocalDate naechsteAm) {

	/** @param nachkommastellen die der Währung des Vertrags, für {@code betrag} ({@link Geld#fuerAusgabe}) */
	static @Nullable VertragPreissteigerungAntwort aus(@Nullable VertragPreissteigerung steigerung,
			int nachkommastellen) {
		return steigerung == null ? null : new VertragPreissteigerungAntwort(steigerung.art(), steigerung.prozent(),
				Geld.fuerAusgabe(steigerung.betrag(), nachkommastellen), steigerung.rhythmus(), steigerung.naechsteAm());
	}

}
