package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;

import java.time.LocalDate;

/** Die Angaben des Dialogs „Wieder aufnehmen“ ({@code VertragWiederaufnahme}), die {@link Wiederaufnahmeregeln} prüft. */
public interface Wiederaufnahmeangabe {

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String datum();

	default LocalDate datumAlsDatum() {
		return Datumswerte.wert(datum());
	}

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String laufzeitende();

	default LocalDate laufzeitendeAlsDatum() {
		return Datumswerte.wert(laufzeitende());
	}

	Verlaengerung verlaengerung();

}
