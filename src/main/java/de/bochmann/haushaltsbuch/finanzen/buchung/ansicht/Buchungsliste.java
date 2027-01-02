package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Monatsbilanz;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kategoriezeile;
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
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Die Buchungen eines Kontos nach Monaten (KO-2, KO-8, KO-12), ohne Spring und Datenbank: ohne Suche genau ein
 * Kalendermonat ({@link #monat}), mit Suche alle Monate mit Treffern ({@link #monate}), dazu die wählbaren Monate
 * ({@link #monatswahl}). Warum monatsweise: ADR 0056.
 */
public final class Buchungsliste {

	/** Neueste zuerst; bei gleichem Tag die gespeicherten in der Reihenfolge, in der sie kommen. */
	private static final Comparator<MonatsbuchungAntwort> NEUESTE_ZUERST = Comparator
			.comparing(MonatsbuchungAntwort::datum, Comparator.reverseOrder())
			.thenComparing(buchung -> !buchung.gespeichert());

	private Buchungsliste() {
	}

	/**
	 * Welche Monate sich wählen lassen (KO-12). Bedeutung: {@code docs/api/finanzen.md}, Abschnitt „Buchungen
	 * auflisten“.
	 *
	 * @param erster ältester Monat mit einem Eintrag; {@code null} ohne
	 * @param letzter der laufende oder der neueste Monat mit einem Eintrag, wenn der später liegt; {@code null} ohne
	 *        Eintrag
	 * @param mitBuchungen die Monate mit mindestens einem Eintrag, neueste zuerst
	 */
	public record Monatswahl(@Nullable YearMonth erster, @Nullable YearMonth letzter, YearMonth laufender,
			List<YearMonth> mitBuchungen) {

		public Monatswahl {
			mitBuchungen = List.copyOf(mitBuchungen);
		}

		/**
		 * Der Monat, der kommt: {@code monat}, ohne den der laufende; außerhalb von {@code erster} bis {@code letzter}
		 * die nächstliegende Grenze.
		 *
		 * @return {@code null} ohne jeden Eintrag
		 */
		public @Nullable YearMonth gewaehlt(@Nullable YearMonth monat) {
			if (erster == null || letzter == null) {
				return null;
			}
			YearMonth gewuenscht = monat == null ? laufender : monat;
			if (gewuenscht.isBefore(erster)) {
				return erster;
			}
			return gewuenscht.isAfter(letzter) ? letzter : gewuenscht;
		}

		/**
		 * Mit einem Filter nach Kategorie (AN-15): {@link #mitBuchungen} nur die Monate mit Treffern, die Grenzen
		 * bleiben.
		 *
		 * @param tage die Tage der gespeicherten Buchungen, die zum Filter passen
		 */
		public Monatswahl nurMitTreffern(Collection<LocalDate> tage) {
			return new Monatswahl(erster, letzter, laufender, monateNeuesteZuerst(tage));
		}

	}

	/**
	 * @param tage die Tage aller Einträge des Kontos: gespeicherte Buchungen, Anfangsbestand und Ausgleiche
	 * @param laufender der Monat von heute
	 */
	public static Monatswahl monatswahl(Collection<LocalDate> tage, YearMonth laufender) {
		List<YearMonth> monate = monateNeuesteZuerst(tage);
		if (monate.isEmpty()) {
			return new Monatswahl(null, null, laufender, List.of());
		}
		YearMonth neuester = monate.getFirst();
		return new Monatswahl(monate.getLast(), neuester.isAfter(laufender) ? neuester : laufender, laufender, monate);
	}

	private static List<YearMonth> monateNeuesteZuerst(Collection<LocalDate> tage) {
		return List.copyOf(tage.stream()
				.map(YearMonth::from)
				.collect(Collectors.toCollection(() -> new TreeSet<YearMonth>(Comparator.reverseOrder()))));
	}

	/**
	 * Die offenen Buchungen und die Kategorien im ganzen Konto (AN-15), die Kategorien sortiert.
	 *
	 * @param zeilen alle gespeicherten Buchungen des Kontos
	 */
	static BuchungslisteAntwort.Kategorienstand kategorienstand(Collection<Kategoriezeile> zeilen) {
		long offene = zeilen.stream().filter(zeile -> zeile.kategorieId() == null).count();
		List<UUID> kategorien = zeilen.stream()
				.map(Kategoriezeile::kategorieId)
				.filter(Objects::nonNull)
				.distinct()
				.sorted()
				.toList();
		return new BuchungslisteAntwort.Kategorienstand(offene, kategorien);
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
	 * Gruppiert nach Monaten, neueste zuerst, für eine Suche; Monate ohne Treffer fehlen.
	 *
	 * @param buchungen die gespeicherten in der Reihenfolge der Abfrage, dazu die berechneten
	 */
	public static List<BuchungsmonatAntwort> monate(List<MonatsbuchungAntwort> buchungen, Waehrung waehrung) {
		TreeMap<YearMonth, List<MonatsbuchungAntwort>> nachMonat = buchungen.stream()
				.collect(Collectors.groupingBy((MonatsbuchungAntwort buchung) -> YearMonth.from(buchung.datum()),
						() -> new TreeMap<YearMonth, List<MonatsbuchungAntwort>>(Comparator.reverseOrder()),
						Collectors.toList()));
		List<BuchungsmonatAntwort> monate = new ArrayList<>();
		nachMonat.forEach((monat, imMonat) -> monate.add(monat(monat, imMonat, waehrung)));
		return monate;
	}

	/**
	 * Ein Monat, auch ohne Buchungen. Die Summe gibt es ab zwei gespeicherten Buchungen; Anfangsbestand und Ausgleich
	 * zählen weder in ihr noch in Einnahmen und Ausgaben ({@link Monatsbilanz}, KO-2, KO-8).
	 *
	 * @param buchungen die des Monats: die gespeicherten in der Reihenfolge der Abfrage, dazu die berechneten
	 */
	public static BuchungsmonatAntwort monat(YearMonth monat, List<MonatsbuchungAntwort> buchungen,
			Waehrung waehrung) {
		return monat(monat, buchungen, buchung -> true, waehrung);
	}

	/**
	 * Ein Monat mit einem Filter nach Kategorie (AN-15): Liste und Summe nur aus den {@code treffer}n, Einnahmen und
	 * Ausgaben aus allen gespeicherten Buchungen des Monats, wie ohne Filter.
	 *
	 * @param buchungen alle des Monats wie bei {@link #monat(YearMonth, List, Waehrung)}
	 */
	public static BuchungsmonatAntwort monat(YearMonth monat, List<MonatsbuchungAntwort> buchungen,
			Predicate<MonatsbuchungAntwort> treffer, Waehrung waehrung) {
		List<MonatsbuchungAntwort> sortiert = buchungen.stream().filter(treffer).sorted(NEUESTE_ZUERST).toList();
		Monatsbilanz bilanz = Monatsbilanz.aus(gespeicherte(buchungen), monat);
		int stellen = waehrung.nachkommastellen();
		return new BuchungsmonatAntwort(monat, summe(gespeicherte(sortiert), stellen),
				Geld.fuerAusgabe(bilanz.einnahmen(), stellen), Geld.fuerAusgabe(bilanz.ausgaben(), stellen), sortiert);
	}

	private static List<Kontobuchung> gespeicherte(List<MonatsbuchungAntwort> buchungen) {
		return buchungen.stream()
				.filter(MonatsbuchungAntwort::gespeichert)
				.map(buchung -> new Kontobuchung(buchung.datum(), buchung.betragMitVorzeichen(), buchung.herkunft()))
				.toList();
	}

	private static @Nullable BigDecimal summe(List<Kontobuchung> gespeicherte, int nachkommastellen) {
		if (gespeicherte.size() < 2) {
			return null;
		}
		return Geld.fuerAusgabe(gespeicherte.stream().map(Kontobuchung::betrag).reduce(Geld.NULL, BigDecimal::add),
				nachkommastellen);
	}

}
