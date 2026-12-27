package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Eine Buchung, wie sie in einem Kontoauszug steht, für {@link Buchung#ausAuszug} und {@link Buchung#zusammenfuehren}.
 *
 * @param betrag mit Vorzeichen, in der Währung des Kontos
 * @param nameLautBank {@code null}, wenn die Bank keinen nennt
 */
public record Auszugsbuchung(LocalDate datum, BigDecimal betrag, @Nullable String nameLautBank,
		@Nullable String verwendungszweck) {

	public Auszugsbuchung {
		Objects.requireNonNull(datum, "datum");
		betrag = Geld.normiert(betrag);
	}

}
