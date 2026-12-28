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
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Kennzahlen über alle sichtbaren Bankkonten für den Kopf der Finanzübersicht und die Kachel der Startseite (FÜ-3,
 * FÜ-6, FÜ-13, ST-1, ST-2), ohne Spring und Datenbank. Summen stehen in der Haushaltswährung, jedes Konto mit dem
 * heutigen Kurs umgerechnet ({@link Umrechnung}); Konten ohne Buchungen zählen in keiner Summe (FÜ-8).
 * <p>
 * <b>Veränderung im Monat:</b> Einnahmen minus Ausgaben im laufenden Kalendermonat bis heute, wie auf der Seite jedes
 * Kontos ({@link Kontoauswertung#aktuellerMonat}). Nicht einbezogen sind Festgeld und Konten mit Hinweis auf einen
 * alten Auszug (FÜ-7): Bei ihnen fehlt der Monat sicher. Umbuchungen zwischen einbezogenen Konten heben sich auf.
 *
 * @param <T> das Konto, wie der Aufrufer es für die Antwort braucht
 * @param gesamtsaldo Summe der Kontostände; {@code null}, wenn kein Konto Buchungen hat
 * @param girokonten Summe der Girokonten; {@code null} wie {@code gesamtsaldo}, sonst ohne Girokonto {@code 0}
 * @param erspartes Summe von Tagesgeld, Festgeld und Sparkonten; wie {@code girokonten}
 * @param veraenderung in {@code veraenderungMonat}; {@code null}, wenn kein Konto mitzählt
 * @param veraenderungMonat der laufende Monat; {@code null}, wenn kein Konto Buchungen hat
 * @param ausgelassene Konten mit Buchungen, die nicht in der Veränderung zählen, mit ihrem Grund, in der Reihenfolge
 *        der übergebenen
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
		YearMonth monat = mitBuchungen.isEmpty() ? null
				: Objects.requireNonNull(mitBuchungen.getFirst().auswertung().aktuellerMonat()).monat();
		List<Eintrag<T>> einbezogen = mitBuchungen.stream().filter(konto -> grund(konto) == null).toList();
		Betrag veraenderung = einbezogen.isEmpty() ? null : veraenderung(einbezogen, umrechnung);
		List<Ausgelassen<T>> ausgelassene = new ArrayList<>();
		for (Eintrag<T> konto : mitBuchungen) {
			Auslassungsgrund grund = grund(konto);
			if (grund != null) {
				ausgelassene.add(new Ausgelassen<>(konto.konto(), grund));
			}
		}
		List<Eintrag<T>> startseite = konten.stream()
				.sorted(STARTSEITE_REIHENFOLGE)
				.limit(STARTSEITE)
				.toList();
		return new Finanzuebersicht<>(gesamtsaldo, girokonten, erspartes, veraenderung, monat,
				List.copyOf(ausgelassene), aeltesterStand(mitBuchungen),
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

	private static Betrag veraenderung(List<? extends Eintrag<?>> einbezogen, Umrechnung umrechnung) {
		BigDecimal summe = Geld.NULL;
		for (Eintrag<?> konto : einbezogen) {
			Monatsbilanz monat = Objects.requireNonNull(konto.auswertung().aktuellerMonat());
			summe = summe.add(umrechnung.fuerSumme(konto.waehrung(), monat.veraenderung()).orElse(Geld.NULL));
		}
		return new Betrag(summe, umrechnung.ziel()).gerundet();
	}

	/** Warum ein Konto mit Buchungen nicht in der Veränderung zählt; {@code null}, wenn es zählt. */
	private static @Nullable Auslassungsgrund grund(Eintrag<?> konto) {
		if (konto.kontotyp() == Kontotyp.FESTGELD) {
			return Auslassungsgrund.FESTGELD;
		}
		if (konto.tageOhneNeuenAuszug() != null) {
			return Auslassungsgrund.ALTER_AUSZUG;
		}
		return null;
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
