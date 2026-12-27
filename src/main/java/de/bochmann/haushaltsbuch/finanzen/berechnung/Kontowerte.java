package de.bochmann.haushaltsbuch.finanzen.berechnung;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Was {@link Kontoberechnung} aus Buchungen, Auszügen und bekanntem Kontostand eines Kontos berechnet. Bedeutung für die
 * SPA: {@code docs/api/finanzen.md}, Abschnitte „Kontostand“, „Antwort“ und „Bankkonto abrufen“.
 *
 * @param kontostand Anfangsbestand plus alle gespeicherten Buchungen und Ausgleiche; {@code null} ohne Buchungen und
 *        Auszüge
 * @param stand Tag, bis zu dem der letzte Auszug reicht (KS-9); {@code null} ohne Auszug
 * @param buchungenVonHand Buchungen von Hand nach {@code stand}, ohne Auszug alle (KS-9)
 * @param anfangsbestand berechnet aus dem neuesten bekannten Saldo (KS-1 bis KS-3); {@code null} ohne Buchungen und
 *        Auszüge oder ohne Saldo
 * @param anfangsbestandHerleitung woraus der Anfangsbestand berechnet ist; {@code null} wie {@code anfangsbestand}
 * @param ersterBuchungstag frühester Tag einer neuen Buchung: der Tag nach dem Anfangsbestand, alles davor steckt schon
 *        in ihm; {@code null} ohne Saldo, dann gibt es keine Grenze
 * @param abgedeckteZeitraeume die Tage mit Auszug, sortiert, überlappende und aneinandergrenzende zusammengefasst
 * @param ausgleiche nach Datum sortiert (KS-5, KS-13, KS-16)
 * @param fehlendeZeitraeume Tage zwischen den Auszügen, für die Daten fehlen (KS-14), sortiert
 */
public record Kontowerte(
		@Nullable BigDecimal kontostand,
		@Nullable LocalDate stand,
		int buchungenVonHand,
		@Nullable KontostandAm anfangsbestand,
		@Nullable Herleitung anfangsbestandHerleitung,
		@Nullable LocalDate ersterBuchungstag,
		List<Auszugszeitraum> abgedeckteZeitraeume,
		List<Ausgleich> ausgleiche,
		List<Auszugszeitraum> fehlendeZeitraeume) {

	/** Ein Konto ohne Buchungen, Auszüge und bekannten Kontostand. */
	public static final Kontowerte LEER = new Kontowerte(null, null, 0, null, null, null, List.of(), List.of(),
			List.of());

	public Kontowerte {
		abgedeckteZeitraeume = List.copyOf(abgedeckteZeitraeume);
		ausgleiche = List.copyOf(ausgleiche);
		fehlendeZeitraeume = List.copyOf(fehlendeZeitraeume);
	}

}
