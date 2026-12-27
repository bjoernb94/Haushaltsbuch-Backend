package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Was die {@code finanzen.berechnung.Kontoberechnung} aus diesem Paket für ein Konto braucht
 * ({@link Buchungsauswertung#grundlage}).
 *
 * @param buchungen alle gespeicherten Buchungen des Kontos, in der Reihenfolge, in der sie angelegt wurden
 * @param bekannterKontostand der gespeicherte bekannte Kontostand, wenn es einen gibt
 */
public record Kontogrundlage(List<Bestandsbuchung> buchungen, @Nullable KontostandAm bekannterKontostand) {

	public Kontogrundlage {
		buchungen = List.copyOf(buchungen);
	}

}
