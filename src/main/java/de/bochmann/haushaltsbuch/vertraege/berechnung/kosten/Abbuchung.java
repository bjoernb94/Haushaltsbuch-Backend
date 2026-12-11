package de.bochmann.haushaltsbuch.vertraege.berechnung.kosten;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine Abbuchung im laufenden Jahr mit dem an ihrem Tag gültigen Preis, voll (ohne Anteil); siehe
 * {@link Kostenberechnung#abbuchungenImJahr(de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsdaten,
 * de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisliste,
 * de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisprognose)}. Die Übersicht rechnet jede mit dem Kurs
 * ihres Tages in die Haushaltswährung um.
 */
public record Abbuchung(LocalDate datum, BigDecimal betrag) {
}
