package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Ein Kontostand am Ende eines Tages: der bekannte Kontostand, aus dem {@link Kontoberechnung} den Anfangsbestand
 * zurückrechnet, oder der Anfangsbestand selbst.
 *
 * @param betrag in der Währung des Kontos, darf negativ sein
 */
public record KontostandAm(LocalDate datum, BigDecimal betrag) {

	public KontostandAm {
		Objects.requireNonNull(datum, "datum");
		betrag = Geld.normiert(Objects.requireNonNull(betrag, "betrag"));
	}

}
