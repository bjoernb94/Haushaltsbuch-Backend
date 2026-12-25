package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Eine gespeicherte Buchung, soweit die {@link Kontoberechnung} sie braucht.
 *
 * @param betrag mit Vorzeichen: Ausgaben negativ, in der Währung des Kontos
 * @param herkunft {@link Buchungsherkunft#IMPORT} oder {@link Buchungsherkunft#VON_HAND}
 */
public record Kontobuchung(LocalDate datum, BigDecimal betrag, Buchungsherkunft herkunft) {

	public Kontobuchung {
		Objects.requireNonNull(datum, "datum");
		Objects.requireNonNull(betrag, "betrag");
		if (!herkunft.gespeichert()) {
			throw new IllegalArgumentException("Only stored bookings are calculated, not " + herkunft);
		}
		betrag = Geld.normiert(betrag);
	}

	/** Steht in einem Kontoauszug; bis zum Import (#325) heißt das: importiert. */
	boolean imAuszug() {
		return herkunft == Buchungsherkunft.IMPORT;
	}

}
