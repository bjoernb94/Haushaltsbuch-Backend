package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Welche Monate die Auszüge eines Kontos ganz abdecken, und was in ihnen gebucht ist (KO-8, FÜ-3), ohne Spring und
 * Datenbank. Ein Monat ist abgedeckt, wenn
 * <ul>
 *   <li>die Auszüge jeden seiner Tage enthalten (PDF und XML nennen ihren Zeitraum), oder</li>
 *   <li>eine CSV Buchungen in ihm hat und es im Monat davor und danach Daten gibt, Tage eines Auszugs gleich welcher
 *   Art. Eine CSV reicht nur von der ersten bis zur letzten Buchung (KS-15); ob die Tage davor fehlen oder nur ohne
 *   Buchung sind (Wochenende), lässt sich so nicht sagen. Darum zählen ihr erster und letzter Monat erst, wenn
 *   Daten davor und danach zeigen, dass der Monat ganz dazwischen liegt.</li>
 * </ul>
 * Ein Monat mit einem fehlenden Zeitraum (KS-14) ist nie abgedeckt.
 */
public final class Monatsabdeckung {

	private Monatsabdeckung() {
	}

	/**
	 * @param auszuege alle Auszüge des Kontos, wie für {@link Kontoberechnung#werte}
	 * @param werte aus {@link Kontoberechnung#werte} mit denselben Auszügen
	 * @return aufsteigend; leer ohne Auszüge
	 */
	public static List<YearMonth> abgedeckteMonate(List<Auszug> auszuege, Kontowerte werte) {
		List<Auszugszeitraum> abgedeckt = werte.abgedeckteZeitraeume();
		if (abgedeckt.isEmpty()) {
			return List.of();
		}
		Set<YearMonth> mitDaten = new HashSet<>();
		Set<YearMonth> mitCsv = new HashSet<>();
		for (Auszug auszug : auszuege) {
			for (YearMonth monat = YearMonth.from(auszug.von()); !monat.isAfter(YearMonth.from(auszug.bis()));
					monat = monat.plusMonths(1)) {
				mitDaten.add(monat);
				if (auszug.csv()) {
					mitCsv.add(monat);
				}
			}
		}
		List<YearMonth> monate = new ArrayList<>();
		YearMonth letzter = YearMonth.from(abgedeckt.getLast().bis());
		for (YearMonth monat = YearMonth.from(abgedeckt.getFirst().von()); !monat.isAfter(letzter);
				monat = monat.plusMonths(1)) {
			if (beruehrt(werte.fehlendeZeitraeume(), monat)) {
				continue;
			}
			YearMonth dieser = monat;
			boolean ganz = abgedeckt.stream().anyMatch(zeitraum -> enthaelt(zeitraum, dieser));
			boolean csvMitNachbarn = mitCsv.contains(monat) && mitDaten.contains(monat.minusMonths(1))
					&& mitDaten.contains(monat.plusMonths(1));
			if (ganz || csvMitNachbarn) {
				monate.add(monat);
			}
		}
		return List.copyOf(monate);
	}

	/**
	 * Einnahmen und Ausgaben eines Monats aus den gespeicherten Buchungen, aus Auszügen und von Hand; Anfangsbestand
	 * und Ausgleich sind keine Buchungen und zählen nicht (KO-8).
	 */
	public static Monatsbilanz bilanz(List<Kontobuchung> buchungen, YearMonth monat) {
		BigDecimal einnahmen = Geld.NULL;
		BigDecimal ausgaben = Geld.NULL;
		for (Kontobuchung buchung : buchungen) {
			if (!YearMonth.from(buchung.datum()).equals(monat)) {
				continue;
			}
			if (buchung.betrag().signum() > 0) {
				einnahmen = einnahmen.add(buchung.betrag());
			}
			else {
				ausgaben = ausgaben.subtract(buchung.betrag());
			}
		}
		return new Monatsbilanz(monat, Geld.normiert(einnahmen), Geld.normiert(ausgaben));
	}

	private static boolean enthaelt(Auszugszeitraum zeitraum, YearMonth monat) {
		return !zeitraum.von().isAfter(monat.atDay(1)) && !zeitraum.bis().isBefore(monat.atEndOfMonth());
	}

	private static boolean beruehrt(List<Auszugszeitraum> zeitraeume, YearMonth monat) {
		LocalDate erster = monat.atDay(1);
		LocalDate letzter = monat.atEndOfMonth();
		return zeitraeume.stream()
				.anyMatch(zeitraum -> !zeitraum.von().isAfter(letzter) && !zeitraum.bis().isBefore(erster));
	}

}
