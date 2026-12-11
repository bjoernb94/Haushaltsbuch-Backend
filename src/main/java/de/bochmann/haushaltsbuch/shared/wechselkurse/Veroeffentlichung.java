package de.bochmann.haushaltsbuch.shared.wechselkurse;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Wann die EZB neue Kurse veröffentlicht: an Werktagen (Montag bis Freitag) gegen {@code uhrzeit} (Ortszeit der
 * Anwendung, Europe/Berlin). An TARGET-Feiertagen gibt es keine Kurse; die kennt die Anwendung nicht, ein dort
 * fehlender Tag wird bis zum Ende des Tages erneut versucht (siehe {@link Wechselkurse}).
 */
record Veroeffentlichung(LocalTime uhrzeit) {

	/**
	 * Die letzte Veröffentlichung bis {@code jetzt}, die Kurse des Monats bringt; leer, wenn im Monat bis jetzt keine
	 * war (Monat in der Zukunft, erste Tage vor der ersten Veröffentlichung).
	 */
	Optional<LocalDateTime> letzte(YearMonth monat, LocalDateTime jetzt) {
		LocalDate letzterTag = monat.atEndOfMonth();
		LocalDate tag = jetzt.toLocalDate().isBefore(letzterTag) ? jetzt.toLocalDate() : letzterTag;
		for (; !tag.isBefore(monat.atDay(1)); tag = tag.minusDays(1)) {
			LocalDateTime zeitpunkt = tag.atTime(uhrzeit);
			if (werktag(tag) && !zeitpunkt.isAfter(jetzt)) {
				return Optional.of(zeitpunkt);
			}
		}
		return Optional.empty();
	}

	private static boolean werktag(LocalDate tag) {
		return tag.getDayOfWeek() != DayOfWeek.SATURDAY && tag.getDayOfWeek() != DayOfWeek.SUNDAY;
	}

}
