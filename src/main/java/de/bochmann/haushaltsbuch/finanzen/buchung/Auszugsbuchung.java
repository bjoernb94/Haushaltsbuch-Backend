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
		@Nullable String verwendungszweck, Bankangaben bankangaben) {

	public Auszugsbuchung {
		Objects.requireNonNull(datum, "datum");
		Objects.requireNonNull(bankangaben, "bankangaben");
		betrag = Geld.normiert(betrag);
	}

	/** Dieselbe Buchung, fehlende Angaben der Bank aus einer weiteren Datei ergänzt ({@link Bankangaben#ergaenzt}). */
	public Auszugsbuchung ergaenzt(Bankangaben weitere) {
		return new Auszugsbuchung(datum, betrag, nameLautBank, verwendungszweck, bankangaben.ergaenzt(weitere));
	}

}
