package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Angaben, mit denen ein Vertrag wieder aufgenommen wird ({@link Vertrag#wiederaufnehmen}); aus der Anfrage
 * {@code bearbeitung.VertragWiederaufnahme} ohne ihre Version.
 *
 * @param datum erster Tag nach der Unterbrechung
 * @param laufzeitende wie beim Ändern auch bei nicht kündbaren Verträgen gespeichert
 * @param verlaengerung bei nicht kündbaren Verträgen ignoriert
 * @param kuendigungsfristMonate bei nicht kündbaren Verträgen ignoriert
 * @param betrag neuer Preis ab {@code datum}; leer, wenn sich der Preis nicht ändert
 */
public record Wiederaufnahme(
		LocalDate datum,
		@Nullable LocalDate laufzeitende,
		@Nullable Verlaengerung verlaengerung,
		@Nullable Integer kuendigungsfristMonate,
		@Nullable BigDecimal betrag) {
}
