package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.saldo.Salden;

import java.util.List;
import java.util.Objects;

/**
 * Was die {@code finanzen.berechnung.Kontoberechnung} aus diesem Paket für ein Konto braucht
 * ({@link Buchungsauswertung#grundlage}).
 *
 * @param buchungen alle gespeicherten Buchungen des Kontos, in der Reihenfolge, in der sie angelegt wurden
 * @param salden die übernommenen Auszüge mit ihren Salden und der Kontostand vor der ersten Buchung
 */
public record Kontogrundlage(List<Bestandsbuchung> buchungen, Salden salden) {

	public Kontogrundlage {
		buchungen = List.copyOf(buchungen);
		Objects.requireNonNull(salden, "salden");
	}

}
