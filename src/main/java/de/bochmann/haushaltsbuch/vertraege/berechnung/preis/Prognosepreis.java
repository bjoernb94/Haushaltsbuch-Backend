package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein prognostizierter Preis, siehe {@link Preisprognose}. */
public record Prognosepreis(LocalDate ab, BigDecimal betrag) {
}
