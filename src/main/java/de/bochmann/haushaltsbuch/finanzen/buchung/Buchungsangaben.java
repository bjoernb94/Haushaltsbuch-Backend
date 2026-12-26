package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Angaben einer Buchung von Hand für {@link Buchung#setzen}, aus einer geprüften Anfrage.
 *
 * @param betrag ohne Vorzeichen, größer 0; das Vorzeichen folgt aus {@code richtung}
 * @param name {@code null} nur bei einer Buchung aus einem Auszug, dann gilt der Name der Bank
 */
public record Buchungsangaben(Buchungsrichtung richtung, BigDecimal betrag, LocalDate datum, @Nullable String name,
		@Nullable String verwendungszweck) {

	public Buchungsangaben {
		betrag = Geld.normiert(betrag);
	}

	BigDecimal betragMitVorzeichen() {
		return richtung == Buchungsrichtung.AUSGABE ? betrag.negate() : betrag;
	}

}
