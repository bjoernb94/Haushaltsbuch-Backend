package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Was die {@code finanzen.berechnung.Kontoberechnung} aus diesem Paket für ein Konto braucht
 * ({@link Buchungsauswertung#grundlage}).
 *
 * @param buchungen alle gespeicherten Buchungen des Kontos
 * @param bekannterKontostand der gespeicherte bekannte Kontostand, wenn es einen gibt
 */
public record Kontogrundlage(List<Kontobuchung> buchungen, @Nullable KontostandAm bekannterKontostand) {

	public Kontogrundlage {
		buchungen = List.copyOf(buchungen);
	}

}
