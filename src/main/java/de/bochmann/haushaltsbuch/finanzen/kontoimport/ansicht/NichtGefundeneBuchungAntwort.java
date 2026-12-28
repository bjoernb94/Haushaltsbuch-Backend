package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.NichtGefundenAuswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Eine Buchung von Hand, die in den Auszügen fehlt. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Nicht gefundene Buchungen“.
 */
public record NichtGefundeneBuchungAntwort(
		UUID id,
		LocalDate datum,
		BigDecimal betrag,
		@Nullable String name,
		@Nullable String verwendungszweck,
		NichtGefundenAuswahl auswahl) {

	static NichtGefundeneBuchungAntwort aus(Vorschau.NichtGefunden buchung, Waehrung waehrung) {
		return new NichtGefundeneBuchungAntwort(buchung.buchung(), buchung.datum(),
				Objects.requireNonNull(KontoimportVorschauAntwort.betrag(buchung.betrag(), waehrung)), buchung.name(),
				buchung.verwendungszweck(), buchung.auswahl());
	}

}
