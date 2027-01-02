package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsangaben;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Die gemeinsamen Felder von „Buchung erfassen“ ({@link BuchungAnfrage}) und „Buchung bearbeiten“
 * ({@link BuchungAenderung}), damit der {@link BuchungService} beide gleich prüft.
 */
sealed interface Buchungsformular permits BuchungAnfrage, BuchungAenderung {

	Buchungsrichtung richtung();

	String betrag();

	String datum();

	@Nullable String name();

	@Nullable String verwendungszweck();

	@Nullable UUID kategorieId();

	/** Die Angaben für {@code Buchung#setzen}, nachdem die Feldregeln geprüft sind. */
	default Buchungsangaben angaben() {
		return new Buchungsangaben(richtung(), Dezimalzahlen.wert(betrag()), Datumswerte.wert(datum()), name(),
				verwendungszweck());
	}

}
