package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;

import java.time.LocalDate;
import java.util.Map;

/**
 * Die Vorbedingungen der Wiederaufnahme (ADR 0023): Sie gelten nur für diese Aktion, nicht für jeden gespeicherten
 * Zustand, und sind daher keine {@link Vertragsregeln} (ADR 0024). {@code NachVertragsende} hängt über die
 * Verlängerung von „heute“ ab; eine Verlängerung bzw. ein Laufzeitende verlangt nur die Wiederaufnahme, beim Anlegen
 * und Ändern sind beide frei; und ohne Lücke entsteht keine Unterbrechung, sodass erst hier auffällt, wenn das
 * Laufzeitende vor der Wiederaufnahme liegt. Dass es keinen zweiten Preis am Tag gibt, prüfen danach die
 * {@link Vertragsregeln}. Die Codes stehen in {@code docs/api/vertraege.md}.
 */
public final class Wiederaufnahmeregeln {

	private Wiederaufnahmeregeln() {
	}

	/**
	 * Prüft in der Reihenfolge der Felder im Dialog.
	 *
	 * @param kuendbar wie am gespeicherten Vertrag
	 * @param vertragsende der letzte Tag vor der Wiederaufnahme
	 * @throws UngueltigeEingabeException beim ersten Verstoß
	 */
	public static void pruefe(Wiederaufnahmeangabe wiederaufnahme, boolean kuendbar, LocalDate vertragsende) {
		LocalDate datum = wiederaufnahme.datumAlsDatum();
		LocalDate laufzeitende = wiederaufnahme.laufzeitendeAlsDatum();
		if (!datum.isAfter(vertragsende)) {
			throw new UngueltigeEingabeException("datum", "NachVertragsende", Map.of("vertragsende", vertragsende),
					"Resumption %s must be after the end of the contract (%s).".formatted(datum, vertragsende));
		}
		if (kuendbar) {
			if (wiederaufnahme.verlaengerung() == null) {
				throw new UngueltigeEingabeException("verlaengerung", "NotNull",
						"A cancellable contract needs a renewal.");
			}
			if (wiederaufnahme.verlaengerung() == Verlaengerung.KEINE && wiederaufnahme.laufzeitende() == null) {
				throw new UngueltigeEingabeException("verlaengerung", "LaufzeitendeBeiEnde",
						"Without renewal the contract needs an end of term.");
			}
		}
		if (laufzeitende != null && laufzeitende.isBefore(datum)) {
			// Derselbe Code wie am Vertrag (Vertragsregeln), mit demselben Parameter: Beginn ist hier die Wiederaufnahme.
			throw new UngueltigeEingabeException("laufzeitende", "LaufzeitendeNachBeginn", Map.of("beginn", datum),
					"End of term %s is before the resumption %s.".formatted(laufzeitende, datum));
		}
	}

}
