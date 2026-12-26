package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;

import java.time.LocalDate;

/** Tage mit Kontoauszug, beide eingeschlossen; siehe {@code docs/api/finanzen.md}, Abschnitt „Bankkonto abrufen“. */
record AbgedeckterZeitraumAntwort(LocalDate von, LocalDate bis) {

	static AbgedeckterZeitraumAntwort aus(Auszugszeitraum zeitraum) {
		return new AbgedeckterZeitraumAntwort(zeitraum.von(), zeitraum.bis());
	}

}
