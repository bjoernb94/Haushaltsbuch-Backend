package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Blättern nach ganzen Monaten und Monatssummen (KO-2), ohne Spring und Datenbank. Geblättert wird nicht mit
 * {@code Pageable}, damit jede Monatssumme alle Buchungen ihres Monats enthält (ADR 0047): Eine Seite sammelt Monate,
 * neueste zuerst, bis mindestens {@value #MINDESTENS} gespeicherte Buchungen zusammen sind.
 */
public final class Buchungsliste {

	/** So viele gespeicherte Buchungen hat eine Seite mindestens, außer der letzten. */
	static final int MINDESTENS = 50;

	/** Neueste zuerst; bei gleichem Tag die gespeicherten in der Reihenfolge, in der sie kommen. */
	private static final Comparator<MonatsbuchungAntwort> NEUESTE_ZUERST = Comparator
			.comparing(MonatsbuchungAntwort::datum, Comparator.reverseOrder())
			.thenComparing(buchung -> !buchung.gespeichert());

	private Buchungsliste() {
	}

	/**
	 * Die Monate einer Seite.
	 *
	 * @param von erster Tag des ältesten Monats der Seite
	 * @param bis letzter Tag des neuesten
	 * @param naechsterMonat der neueste Monat der nächsten Seite; {@code null} auf der letzten
	 */
	public record Seite(LocalDate von, LocalDate bis, @Nullable YearMonth naechsterMonat) {

		public boolean enthaelt(LocalDate tag) {
			return !tag.isBefore(von) && !tag.isAfter(bis);
		}

	}

	/**
	 * @param gespeicherte die Tage aller gespeicherten Buchungen des Kontos
	 * @param berechnete die Tage von Anfangsbestand und Ausgleichen; sie geben einen Monat, zählen aber nicht mit
	 * @param ab der neueste Monat der Seite; ohne Buchungen in ihm beginnt sie mit dem nächstälteren, {@code null}: mit
	 *        dem neuesten überhaupt
	 * @return {@code null}, wenn es ab da keine Buchung gibt
	 */
	public static @Nullable Seite seite(Collection<LocalDate> gespeicherte, Collection<LocalDate> berechnete,
			@Nullable YearMonth ab) {
		NavigableMap<YearMonth, Integer> anzahl = new TreeMap<>(Comparator.reverseOrder());
		gespeicherte.forEach(tag -> anzahl.merge(YearMonth.from(tag), 1, Integer::sum));
		berechnete.forEach(tag -> anzahl.merge(YearMonth.from(tag), 0, Integer::sum));
		NavigableMap<YearMonth, Integer> monate = ab == null ? anzahl : anzahl.tailMap(ab, true);
		if (monate.isEmpty()) {
			return null;
		}
		YearMonth neuester = monate.firstKey();
		YearMonth aeltester = neuester;
		int zusammen = 0;
		for (Map.Entry<YearMonth, Integer> monat : monate.entrySet()) {
			if (zusammen >= MINDESTENS) {
				break;
			}
			aeltester = monat.getKey();
			zusammen += monat.getValue();
		}
		return new Seite(aeltester.atDay(1), neuester.atEndOfMonth(), monate.higherKey(aeltester));
	}

	/**
	 * Das Label einer Buchung (KO-4): Von Hand an einem Tag, den ein Auszug abdeckt, steht sie noch nicht darin, sonst
	 * ist sie „von Hand erfasst“; aus einem Auszug hat sie keins.
	 *
	 * @param abgedeckt die Tage mit Auszug ({@code Kontowerte.abgedeckteZeitraeume})
	 */
	static @Nullable Buchungskennzeichen kennzeichen(Buchungsherkunft herkunft, LocalDate tag,
			List<Auszugszeitraum> abgedeckt) {
		return switch (herkunft) {
			case IMPORT -> null;
			case VON_HAND -> abgedeckt.stream()
					.anyMatch(zeitraum -> !tag.isBefore(zeitraum.von()) && !tag.isAfter(zeitraum.bis()))
					? Buchungskennzeichen.NOCH_NICHT_IM_AUSZUG : Buchungskennzeichen.VON_HAND_ERFASST;
			case ANFANGSBESTAND, AUSGLEICH -> Buchungskennzeichen.AUTOMATISCH_BERECHNET;
		};
	}

	/**
	 * Gruppiert nach Monaten, neueste zuerst. Die Summe gibt es ab zwei gespeicherten Buchungen; Anfangsbestand und
	 * Ausgleich zählen nicht mit (KO-2).
	 *
	 * @param buchungen die gespeicherten in der Reihenfolge der Abfrage, dazu die berechneten
	 */
	public static List<BuchungsmonatAntwort> monate(List<MonatsbuchungAntwort> buchungen, Waehrung waehrung) {
		TreeMap<YearMonth, List<MonatsbuchungAntwort>> nachMonat = buchungen.stream()
				.sorted(NEUESTE_ZUERST)
				.collect(Collectors.groupingBy((MonatsbuchungAntwort buchung) -> YearMonth.from(buchung.datum()),
						() -> new TreeMap<YearMonth, List<MonatsbuchungAntwort>>(Comparator.reverseOrder()),
						Collectors.toList()));
		List<BuchungsmonatAntwort> monate = new ArrayList<>();
		nachMonat.forEach((monat, imMonat) -> monate.add(new BuchungsmonatAntwort(monat, summe(imMonat, waehrung),
				imMonat)));
		return monate;
	}

	private static @Nullable BigDecimal summe(List<MonatsbuchungAntwort> imMonat, Waehrung waehrung) {
		List<BigDecimal> betraege = imMonat.stream()
				.filter(MonatsbuchungAntwort::gespeichert)
				.map(MonatsbuchungAntwort::betragMitVorzeichen)
				.toList();
		if (betraege.size() < 2) {
			return null;
		}
		return Geld.fuerAusgabe(betraege.stream().reduce(Geld.NULL, BigDecimal::add), waehrung.nachkommastellen());
	}

}
