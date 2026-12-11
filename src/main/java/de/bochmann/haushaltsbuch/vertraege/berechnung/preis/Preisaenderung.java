package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Die nächste bekannte Preisänderung eines Vertrags; siehe {@link Preisliste#naechsteAenderung}. */
public record Preisaenderung(LocalDate ab, BigDecimal betrag, Preisaenderungsart art) {
}
