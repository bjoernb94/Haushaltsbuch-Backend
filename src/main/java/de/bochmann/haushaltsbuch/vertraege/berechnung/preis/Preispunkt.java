package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein Punkt im Preisverlauf für das Diagramm; siehe {@link Preisberechnung#preisverlauf}. */
public record Preispunkt(LocalDate ab, BigDecimal betrag, Preispunktart art) {
}
