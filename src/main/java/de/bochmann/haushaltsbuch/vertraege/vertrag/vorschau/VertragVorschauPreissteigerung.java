package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Steigerungsangabe;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Preissteigerung in der Vorschau: geprüft wie {@code VertragPreissteigerungAnfrage}, aber ohne Pflicht und ohne
 * {@code PassenderWert} ({@link Vertragsregeln.Regeldaten#entwurf}). Ist sie unvollständig, rechnet die Vorschau keine Prognose (siehe
 * {@link Steigerungsangabe#regel}).
 */
public record VertragVorschauPreissteigerung(
		@Nullable Steigerungsart art,
		@DecimalMin(value = "0", inclusive = false) @DecimalMax("100") @Digits(integer = 3, fraction = 2)
		@Nullable BigDecimal prozent,
		@Positive @Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN) @Nullable BigDecimal betrag,
		@Nullable Erhoehungsrhythmus rhythmus,
		@PlausiblesDatum @Nullable LocalDate naechsteAm) implements Steigerungsangabe {
}
