package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Angaben einer Buchung von Hand für {@link Buchung#setzen}, aus einer geprüften Anfrage.
 *
 * @param betrag ohne Vorzeichen, größer 0; das Vorzeichen folgt aus {@code richtung}
 * @param name {@code null} nur bei einer Buchung aus einem Auszug, dann gilt der Name der Bank
 */
record Buchungsangaben(Buchungsrichtung richtung, BigDecimal betrag, LocalDate datum, @Nullable String name,
		@Nullable String verwendungszweck) {

	Buchungsangaben {
		betrag = Geld.normiert(betrag);
	}

	static Buchungsangaben aus(Buchungsformular formular) {
		return new Buchungsangaben(formular.richtung(), Dezimalzahlen.wert(formular.betrag()),
				Datumswerte.wert(formular.datum()), formular.name(), formular.verwendungszweck());
	}

	BigDecimal betragMitVorzeichen() {
		return richtung == Buchungsrichtung.AUSGABE ? betrag.negate() : betrag;
	}

}
