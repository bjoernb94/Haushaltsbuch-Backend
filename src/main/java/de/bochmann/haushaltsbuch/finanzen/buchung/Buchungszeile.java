package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Nur was die Berechnung braucht, ohne Texte: So lädt der Kontostand vieler Konten wenig. */
public record Buchungszeile(UUID id, UUID bankkontoId, LocalDate datum, BigDecimal betrag, Buchungsherkunft herkunft) {

	Kontobuchung kontobuchung() {
		return new Kontobuchung(datum, betrag, herkunft);
	}

}
