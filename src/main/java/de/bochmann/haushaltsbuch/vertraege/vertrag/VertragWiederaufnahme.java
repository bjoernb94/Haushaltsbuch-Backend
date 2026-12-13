package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Wiederaufnahmeangabe;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Wiederaufnahmeregeln;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Angaben des Dialogs „Wieder aufnehmen“ für einen gekündigten oder beendeten Vertrag. Die Vorbedingungen (nach dem
 * Vertragsende, Laufzeit bei kündbaren) prüft {@link Wiederaufnahmeregeln}, danach der Vertrag seine
 * {@link Vertragsregeln} (kein zweiter eingetragener Preis am Tag); siehe {@code docs/api/vertraege.md}.
 *
 * @param version wie beim Ändern
 * @param datum erster Tag nach der Unterbrechung; liegt er direkt nach dem Vertragsende, geht es ohne Unterbrechung
 *        weiter
 * @param laufzeitende neue Mindestlaufzeit; bei nicht kündbaren Verträgen ignoriert
 * @param verlaengerung Pflicht bei kündbaren Verträgen, bei nicht kündbaren ignoriert
 * @param kuendigungsfristMonate bei nicht kündbaren Verträgen ignoriert
 * @param betrag neuer Preis ab {@code datum} in der Währung des Vertrags; leer, wenn er sich nicht ändert
 */
record VertragWiederaufnahme(
		@NotNull Long version,
		@NotNull @PlausiblesDatum LocalDate datum,
		@PlausiblesDatum @Nullable LocalDate laufzeitende,
		@Nullable Verlaengerung verlaengerung,
		@Min(0) @Max(24) @Nullable Integer kuendigungsfristMonate,
		@Positive @Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN) @Nullable BigDecimal betrag) implements Wiederaufnahmeangabe {

	/** Die Angaben für {@link Vertrag#wiederaufnehmen}, ohne {@code version}. */
	Wiederaufnahme wiederaufnahme() {
		return new Wiederaufnahme(datum, laufzeitende, verlaengerung, kuendigungsfristMonate, betrag);
	}

}
