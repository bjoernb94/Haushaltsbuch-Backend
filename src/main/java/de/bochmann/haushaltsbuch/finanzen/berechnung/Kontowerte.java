package de.bochmann.haushaltsbuch.finanzen.berechnung;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Was {@link Kontoberechnung} aus Buchungen, Auszügen und bekanntem Kontostand eines Kontos berechnet. Bedeutung für die
 * SPA: {@code docs/api/finanzen.md}, Abschnitte „Antwort“ und „Bankkonto abrufen“.
 *
 * @param kontostand Anfangsbestand plus alle gespeicherten Buchungen; {@code null} ohne Buchungen
 * @param stand Tag, bis zu dem der letzte Auszug reicht (KS-9); {@code null} ohne Auszug
 * @param buchungenVonHand Buchungen von Hand nach {@code stand}, ohne Auszug alle (KS-9)
 * @param anfangsbestand berechnet aus dem bekannten Kontostand (KS-1, KS-3); {@code null} ohne Buchungen oder ohne
 *        bekannten Kontostand
 * @param ersterBuchungstag frühester Tag einer neuen Buchung: der Tag nach dem Anfangsbestand, alles davor steckt schon
 *        in ihm; {@code null} ohne bekannten Kontostand, dann gibt es keine Grenze
 * @param abgedeckteZeitraeume die Tage mit Auszug, sortiert, überlappende und aneinandergrenzende zusammengefasst
 */
public record Kontowerte(
		@Nullable BigDecimal kontostand,
		@Nullable LocalDate stand,
		int buchungenVonHand,
		@Nullable KontostandAm anfangsbestand,
		@Nullable LocalDate ersterBuchungstag,
		List<Auszugszeitraum> abgedeckteZeitraeume) {

	public Kontowerte {
		abgedeckteZeitraeume = List.copyOf(abgedeckteZeitraeume);
	}

}
