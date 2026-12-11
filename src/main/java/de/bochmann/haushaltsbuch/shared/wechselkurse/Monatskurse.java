package de.bochmann.haushaltsbuch.shared.wechselkurse;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;

/**
 * Ein Eintrag im Cache: die Kurse aller Währungen in einem Monat und wann sie geladen wurden.
 *
 * @param kurse je ISO-Code die Einheiten der Währung je Euro nach Tag, nur Tage dieses Monats
 */
record Monatskurse(YearMonth monat, Map<String, NavigableMap<LocalDate, BigDecimal>> kurse, Instant geladenAm) {

	Monatskurse {
		kurse = Map.copyOf(kurse);
	}

	/** Ob die EZB für den Tag Kurse veröffentlicht hatte, als der Monat geladen wurde. */
	boolean enthaelt(LocalDate tag) {
		return kurse.values().stream().anyMatch(reihe -> reihe.containsKey(tag));
	}

	Optional<LocalDate> neuesterTag() {
		return kurse.values().stream()
				.filter(reihe -> !reihe.isEmpty())
				.map(NavigableMap::lastKey)
				.max(LocalDate::compareTo);
	}

}
