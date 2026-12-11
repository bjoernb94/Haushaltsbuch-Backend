package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Eintrag der {@link Preisliste}.
 *
 * @param gueltigAb ab diesem Tag gilt der Preis; beim ersten Eintrag eines Vertrags sein Beginn
 */
public record Preis(LocalDate gueltigAb, BigDecimal betrag, Preisherkunft herkunft) {

	/** Mit den Nachkommastellen ({@link Geld#normiert}), damit gleiche Preise gleich sind. */
	public Preis {
		betrag = Geld.normiert(betrag);
	}

	/** Ein eingetragener Preis. */
	public Preis(LocalDate gueltigAb, BigDecimal betrag) {
		this(gueltigAb, betrag, Preisherkunft.EINGETRAGEN);
	}

}
