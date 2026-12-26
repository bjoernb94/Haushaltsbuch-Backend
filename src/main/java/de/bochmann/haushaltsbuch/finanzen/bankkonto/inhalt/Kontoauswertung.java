package de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt;

import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Was die Buchungen eines Bankkontos für seine Antworten ergeben ({@link Buchungsabfrage}).
 *
 * @param werte Kontostand, Stand, Anfangsbestand und Grenzen aus {@code finanzen.berechnung.Kontoberechnung}
 * @param anzahlBuchungen gespeicherte Buchungen, ohne Anfangsbestand und Ausgleich
 * @param eingegebenerKontostand der bekannte Kontostand, wenn der Nutzer ihn eingegeben hat (KS-3, BE-6); einer aus
 *        einem Auszug fehlt hier, er lässt sich nicht korrigieren (KB-7)
 */
public record Kontoauswertung(Kontowerte werte, long anzahlBuchungen, @Nullable KontostandAm eingegebenerKontostand) {

	/** Ein Konto ohne Buchungen und ohne bekannten Kontostand. */
	public static final Kontoauswertung LEER = new Kontoauswertung(
			new Kontowerte(null, null, 0, null, null, List.of()), 0, null);

	public Kontoauswertung {
		Objects.requireNonNull(werte, "werte");
	}

}
