package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Eine gespeicherte Buchung mit ihren Texten, für den Abgleich mit gelesenen Auszügen in der Import-Vorschau
 * ({@link Buchungsauswertung#grundlage}).
 *
 * @param betrag mit Vorzeichen, in der Währung des Kontos
 * @param herkunft {@link Buchungsherkunft#IMPORT} oder {@link Buchungsherkunft#VON_HAND}
 * @param name der eigene Name; bei {@code IMPORT} {@code null}, solange der Nutzer keinen vergeben hat
 * @param bankangaben {@link Bankangaben#KEINE} bei {@code VON_HAND}; {@code null} wird {@link Bankangaben#KEINE}
 */
public record Bestandsbuchung(UUID id, LocalDate datum, BigDecimal betrag, Buchungsherkunft herkunft,
		@Nullable String name, @Nullable String nameLautBank, @Nullable String verwendungszweck,
		Bankangaben bankangaben) {

	public Bestandsbuchung {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(datum, "datum");
		Objects.requireNonNull(herkunft, "herkunft");
		betrag = Geld.normiert(betrag);
		bankangaben = Bankangaben.oderKeine(bankangaben);
	}

	public Kontobuchung kontobuchung() {
		return new Kontobuchung(datum, betrag, herkunft);
	}

}
