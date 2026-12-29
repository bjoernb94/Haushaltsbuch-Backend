package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Alle Eingaben des Nutzers in der Vorschau für {@link Kontoimport#entscheiden}; Bedeutung:
 * {@code docs/api/finanzen.md}, Abschnitt „Entscheidungen speichern“.
 *
 * @param kontostandAntwort auf den Kontostand-Vergleich (KS-13)
 * @param kontostandBetrag eingegebener Kontostand: für die Kontostand-Frage (KS-3) oder nach {@code NEIN}
 * @param dateien Auswahl je Datei für alle ihre Dubletten
 * @param einzeln Auswahl einzelner Dubletten; je Datei und Stelle höchstens eine
 * @param nichtGefunden je Buchung von Hand, die in den Auszügen fehlt
 */
public record Vorschaueingaben(
		@Nullable Kontostandbestaetigung kontostandAntwort,
		@Nullable BigDecimal kontostandBetrag,
		Map<UUID, Dateiauswahl> dateien,
		List<Einzelauswahl> einzeln,
		Map<UUID, NichtGefundenAuswahl> nichtGefunden) {

	public Vorschaueingaben {
		dateien = Map.copyOf(dateien);
		einzeln = List.copyOf(einzeln);
		nichtGefunden = Map.copyOf(nichtGefunden);
	}

}
