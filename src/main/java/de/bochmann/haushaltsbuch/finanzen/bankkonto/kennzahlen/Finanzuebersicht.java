package de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen;

import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Monatsbilanz;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Kennzahlen über alle sichtbaren Bankkonten für den Kopf der Finanzübersicht und die Kachel der Startseite (FÜ-3,
 * FÜ-6, FÜ-13, ST-1, ST-2), ohne Spring und Datenbank. Summen stehen in der Haushaltswährung, jedes Konto mit dem
 * heutigen Kurs umgerechnet ({@link Umrechnung}); Konten ohne Buchungen zählen in keiner Summe (FÜ-8).
 * <p>
 * <b>Veränderung im Monat:</b> Einnahmen minus Ausgaben im letzten Monat, den alle einbezogenen Konten ganz abdecken
 * ({@code finanzen.berechnung.Monatsabdeckung}). Nicht einbezogen sind Festgeld, Konten mit Hinweis auf einen alten
 * Auszug (FÜ-7), Konten ohne Auszug und Konten, deren erster abgedeckter Monat erst nach dem gefundenen liegt; hat ein
 * Konto vorher eine Lücke, gilt ein früherer Monat. Umbuchungen zwischen einbezogenen Konten heben sich auf.
 *
 * @param <T> das Konto, wie der Aufrufer es für die Antwort braucht
 * @param gesamtsaldo Summe der Kontostände; {@code null}, wenn kein Konto Buchungen hat
 * @param girokonten Summe der Girokonten; {@code null} wie {@code gesamtsaldo}, sonst ohne Girokonto {@code 0}
 * @param erspartes Summe von Tagesgeld, Festgeld und Sparkonten; wie {@code girokonten}
 * @param veraenderung in {@code veraenderungMonat}; {@code null} ohne einen solchen Monat
 * @param veraenderungMonat der Monat der Veränderung; {@code null} ohne
 * @param ausgelassene Konten mit Buchungen, die nicht in der Veränderung zählen, mit ihrem Grund, in der Reihenfolge
 *        der übergebenen; leer ohne {@code veraenderungMonat}
 * @param aeltesterStand das Konto mit dem ältesten Stand, wenn die Konten mit Buchungen und Auszug verschiedene Stände
 *        haben; sonst {@code null}
 * @param kontenOhneBuchungen ob ein Konto keine Buchungen hat und deshalb nicht mitzählt
 * @param umgerechnet ob eine Summe einen umgerechneten Betrag enthält
 * @param unvollstaendig ob in einer Summe ein Konto fehlt, weil es keinen Kurs gab
 * @param kursVom Tag des neuesten Kurses, mit dem für eine Summe umgerechnet wurde; {@code null} ohne Umrechnung
 * @param startseite höchstens {@value #STARTSEITE} Konten in der Reihenfolge von ST-2 ({@link #STARTSEITE_REIHENFOLGE})
 */
public record Finanzuebersicht<T>(
		@Nullable Betrag gesamtsaldo,
		@Nullable Betrag girokonten,
		@Nullable Betrag erspartes,
		@Nullable Betrag veraenderung,
		@Nullable YearMonth veraenderungMonat,
		List<Ausgelassen<T>> ausgelassene,
		@Nullable AeltesterStand<T> aeltesterStand,
		boolean kontenOhneBuchungen,
		boolean umgerechnet,
		boolean unvollstaendig,
		@Nullable LocalDate kursVom,
		List<Eintrag<T>> startseite) {

	public static final int STARTSEITE = 4;

	/**
	 * Ein Konto mit dem, was die Kennzahlen brauchen.
	 *
	 * @param name für die Reihenfolge bei Gleichstand
	 * @param tageOhneNeuenAuszug aus {@link Kontotyp#tageOhneNeuenAuszug}; {@code null} ohne Hinweis
	 * @param kontostandUmgerechnet in der Haushaltswährung, ungerundet; {@code null} ohne Buchungen oder ohne Kurs, in
	 *        der Haushaltswährung der Kontostand selbst
	 */
	public record Eintrag<T>(T konto, String name, Kontotyp kontotyp, Waehrung waehrung, Kontoauswertung auswertung,
			@Nullable Integer tageOhneNeuenAuszug, @Nullable BigDecimal kontostandUmgerechnet) {

		public Eintrag {
			Objects.requireNonNull(konto, "konto");
		}

		/** Mit dem Kontostand in der Haushaltswährung, ohne die Kennzeichen der Summen zu berühren. */
		public static <T> Eintrag<T> aus(T konto, String name, Kontotyp kontotyp, Waehrung waehrung,
				Kontoauswertung auswertung, @Nullable Integer tageOhneNeuenAuszug, Umrechnung umrechnung) {
			BigDecimal kontostand = auswertung.werte().kontostand();
			BigDecimal umgerechnet = kontostand == null ? null
					: umrechnung.ungerundet(waehrung, kontostand).orElse(null);
			return new Eintrag<>(konto, name, kontotyp, waehrung, auswertung, tageOhneNeuenAuszug, umgerechnet);
		}

		BigDecimal kontostand() {
			return Objects.requireNonNull(auswertung.werte().kontostand());
		}

		@Nullable LocalDate stand() {
			return auswertung.werte().stand();
		}

	}

	/** Ein Konto, das nicht in der Veränderung zählt, und warum. */
	public record Ausgelassen<T>(T konto, Auslassungsgrund grund) {
	}

	/** Das Konto mit dem ältesten Stand und dieser Tag. */
	public record AeltesterStand<T>(T konto, LocalDate stand) {
	}

	/**
	 * ST-2: zuerst die Konten mit Hinweis auf einen alten Auszug, die ältesten zuerst; dann die im Minus, die
	 * niedrigsten zuerst; dann die übrigen mit Buchungen, die höchsten zuerst; zuletzt die ohne Buchungen. Verglichen
	 * wird in der Haushaltswährung, ein Konto ohne Kurs steht am Ende seiner Gruppe; bei Gleichstand nach Name.
	 */
	public static final Comparator<Eintrag<?>> STARTSEITE_REIHENFOLGE = Comparator
			.<Eintrag<?>>comparingInt(Finanzuebersicht::gruppe)
			.thenComparing(Finanzuebersicht::rangInGruppe, Comparator.nullsLast(Comparator.naturalOrder()))
			.thenComparing(Eintrag::name, Bank.NAMEN);

	/**
	 * @param konten alle sichtbaren Konten in der Reihenfolge der Finanzübersicht
	 * @param umrechnung für diese Anfrage; sammelt die Kennzeichen der Summen
	 */
	public static <T> Finanzuebersicht<T> aus(List<Eintrag<T>> konten, Umrechnung umrechnung) {
		List<Eintrag<T>> mitBuchungen = konten.stream().filter(konto -> konto.auswertung().hatBuchungen()).toList();
		Betrag gesamtsaldo = null;
		Betrag girokonten = null;
		Betrag erspartes = null;
		if (!mitBuchungen.isEmpty()) {
			gesamtsaldo = kontostaende(mitBuchungen, umrechnung);
			girokonten = kontostaende(mitBuchungen.stream()
					.filter(konto -> !konto.kontotyp().erspartes()).toList(), umrechnung);
			erspartes = kontostaende(mitBuchungen.stream()
					.filter(konto -> konto.kontotyp().erspartes()).toList(), umrechnung);
		}
		Veraenderung<T> veraenderung = veraenderung(mitBuchungen, umrechnung);
		List<Eintrag<T>> startseite = konten.stream()
				.sorted(STARTSEITE_REIHENFOLGE)
				.limit(STARTSEITE)
				.toList();
		return new Finanzuebersicht<>(gesamtsaldo, girokonten, erspartes,
				veraenderung == null ? null : veraenderung.betrag(),
				veraenderung == null ? null : veraenderung.monat(),
				veraenderung == null ? List.of() : veraenderung.ausgelassene(), aeltesterStand(mitBuchungen),
				mitBuchungen.size() < konten.size(), umrechnung.umgerechnet(), umrechnung.unvollstaendig(),
				umrechnung.kursVom(), startseite);
	}

	/**
	 * Zwischensumme einer Bank (FÜ-4) in der Haushaltswährung, erst ab zwei Konten mit Buchungen.
	 *
	 * @return {@code null} bei weniger als zwei Konten mit Buchungen
	 */
	public static @Nullable Betrag zwischensumme(List<? extends Eintrag<?>> konten, Umrechnung umrechnung) {
		List<Eintrag<?>> mitBuchungen = new ArrayList<>();
		for (Eintrag<?> konto : konten) {
			if (konto.auswertung().hatBuchungen()) {
				mitBuchungen.add(konto);
			}
		}
		return mitBuchungen.size() < 2 ? null : kontostaende(mitBuchungen, umrechnung);
	}

	private static Betrag kontostaende(List<? extends Eintrag<?>> konten, Umrechnung umrechnung) {
		return umrechnung.<Eintrag<?>>summe(konten, Eintrag::waehrung, Eintrag::kontostand);
	}

	private record Veraenderung<T>(YearMonth monat, Betrag betrag, List<Ausgelassen<T>> ausgelassene) {
	}

	private static <T> @Nullable Veraenderung<T> veraenderung(List<Eintrag<T>> mitBuchungen, Umrechnung umrechnung) {
		List<Eintrag<T>> kandidaten = mitBuchungen.stream()
				.filter(konto -> konto.kontotyp() != Kontotyp.FESTGELD)
				.filter(konto -> konto.tageOhneNeuenAuszug() == null)
				.filter(konto -> !konto.auswertung().werte().abgedeckteZeitraeume().isEmpty())
				.toList();
		// Je Konto nach Identität: Zwei Einträge können gleich aussehen.
		Map<Eintrag<T>, Map<YearMonth, Monatsbilanz>> monateJeKonto = new IdentityHashMap<>();
		kandidaten.forEach(konto -> monateJeKonto.put(konto, konto.auswertung().abgedeckteMonate().stream()
				.collect(Collectors.toMap(Monatsbilanz::monat, Function.identity()))));
		var moegliche = new TreeSet<YearMonth>(Comparator.reverseOrder());
		monateJeKonto.values().forEach(monate -> moegliche.addAll(monate.keySet()));
		for (YearMonth monat : moegliche) {
			Set<Eintrag<T>> einbezogen = Collections.newSetFromMap(new IdentityHashMap<>());
			boolean passt = true;
			for (Eintrag<T> konto : kandidaten) {
				Map<YearMonth, Monatsbilanz> monate = monateJeKonto.get(konto);
				if (monate.containsKey(monat)) {
					einbezogen.add(konto);
				}
				else if (!beginntSpaeter(konto, monat)) {
					passt = false;
					break;
				}
			}
			if (!passt) {
				continue;
			}
			BigDecimal summe = Geld.NULL;
			for (Eintrag<T> konto : einbezogen) {
				summe = summe.add(umrechnung.fuerSumme(konto.waehrung(),
						monateJeKonto.get(konto).get(monat).veraenderung()).orElse(Geld.NULL));
			}
			List<Ausgelassen<T>> ausgelassene = mitBuchungen.stream()
					.filter(konto -> !einbezogen.contains(konto))
					.map(konto -> new Ausgelassen<>(konto.konto(), grund(konto)))
					.toList();
			return new Veraenderung<>(monat, new Betrag(summe, umrechnung.ziel()).gerundet(), ausgelassene);
		}
		return null;
	}

	/**
	 * Warum ein Konto nicht einbezogen ist: der erste Filter der Kandidaten in {@link #veraenderung}, an dem es
	 * scheitert; besteht es alle, deckt es den gefundenen Monat nicht ab.
	 */
	private static Auslassungsgrund grund(Eintrag<?> konto) {
		if (konto.kontotyp() == Kontotyp.FESTGELD) {
			return Auslassungsgrund.FESTGELD;
		}
		if (konto.auswertung().werte().abgedeckteZeitraeume().isEmpty()) {
			return Auslassungsgrund.OHNE_KONTOAUSZUG;
		}
		if (konto.tageOhneNeuenAuszug() != null) {
			return Auslassungsgrund.ALTER_AUSZUG;
		}
		return Auslassungsgrund.MONAT_NICHT_ABGEDECKT;
	}

	/** Ob der erste Monat, den das Konto ganz abdeckt, erst nach {@code monat} liegt; ohne einen immer. */
	private static boolean beginntSpaeter(Eintrag<?> konto, YearMonth monat) {
		List<Monatsbilanz> monate = konto.auswertung().abgedeckteMonate();
		return monate.isEmpty() || monate.getFirst().monat().isAfter(monat);
	}

	private static <T> @Nullable AeltesterStand<T> aeltesterStand(List<Eintrag<T>> mitBuchungen) {
		List<Eintrag<T>> mitStand = mitBuchungen.stream().filter(konto -> konto.stand() != null).toList();
		if (mitStand.stream().map(Eintrag::stand).distinct().count() < 2) {
			return null;
		}
		Eintrag<T> aeltester = mitStand.stream()
				.min(Comparator.comparing((Eintrag<T> konto) -> Objects.requireNonNull(konto.stand()))
						.thenComparing(Eintrag::name, Bank.NAMEN))
				.orElseThrow();
		return new AeltesterStand<>(aeltester.konto(), Objects.requireNonNull(aeltester.stand()));
	}

	private static int gruppe(Eintrag<?> konto) {
		if (konto.tageOhneNeuenAuszug() != null) {
			return 0;
		}
		if (!konto.auswertung().hatBuchungen()) {
			return 3;
		}
		return konto.kontostand().signum() < 0 ? 1 : 2;
	}

	/** Kleiner kommt zuerst; {@code null} ans Ende der Gruppe. */
	private static @Nullable BigDecimal rangInGruppe(Eintrag<?> konto) {
		return switch (gruppe(konto)) {
			case 0 -> BigDecimal.valueOf(-Objects.requireNonNull(konto.tageOhneNeuenAuszug()));
			case 1 -> konto.kontostandUmgerechnet();
			case 2 -> konto.kontostandUmgerechnet() == null ? null : konto.kontostandUmgerechnet().negate();
			default -> null;
		};
	}

}
