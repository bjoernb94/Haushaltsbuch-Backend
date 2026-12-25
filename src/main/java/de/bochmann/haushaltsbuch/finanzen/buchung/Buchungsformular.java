package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.jspecify.annotations.Nullable;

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

}
