package de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Monatsbilanz;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Kurs;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Kennzahlen über alle Konten (FÜ-3, FÜ-4, FÜ-6, FÜ-13, ST-1, ST-2), ohne Spring. */
class FinanzuebersichtTests {

	private static final LocalDate KURSTAG = LocalDate.parse("2026-12-22");

	/** 1 USD = 0,90 EUR; CHF ohne Kurs (EZB nicht erreichbar). */
	private static final Umrechnung.Kurse KURSE = waehrung -> waehrung == Waehrung.USD
			? Optional.of(new Kurs(KURSTAG, new BigDecimal("0.90"))) : Optional.empty();

	private static Umrechnung umrechnung() {
		return new Umrechnung(Waehrung.EUR, KURSE);
	}

	/** Der laufende Monat der Tests. */
	private static final YearMonth MONAT = YearMonth.parse("2026-12");

	/** Ein Konto für die Tests, aufgebaut mit {@link #mit}. */
	private record Konto(String name, Kontotyp kontotyp, Waehrung waehrung, @Nullable BigDecimal kontostand,
			@Nullable LocalDate stand, @Nullable Integer tageOhneNeuenAuszug, BigDecimal imMonat) {

		Konto mitStand(String stand) {
			return new Konto(name, kontotyp, waehrung, kontostand, LocalDate.parse(stand), tageOhneNeuenAuszug,
					imMonat);
		}

		Konto inWaehrung(Waehrung andere) {
			return new Konto(name, kontotyp, andere, kontostand, stand, tageOhneNeuenAuszug, imMonat);
		}

		Konto alt(int tage) {
			return new Konto(name, kontotyp, waehrung, kontostand, stand, tage, imMonat);
		}

		/** Die Veränderung im laufenden Monat, positiv als Einnahme, sonst als Ausgabe. */
		Konto imMonat(String betrag) {
			return new Konto(name, kontotyp, waehrung, kontostand, stand, tageOhneNeuenAuszug, new BigDecimal(betrag));
		}

		Finanzuebersicht.Eintrag<String> eintrag(Umrechnung umrechnung) {
			List<Auszugszeitraum> zeitraeume = stand == null ? List.of() : List.of(new Auszugszeitraum(stand, stand));
			var werte = new Kontowerte(kontostand, stand, 0, null, null, null, zeitraeume, List.of(), List.of());
			Monatsbilanz monat = kontostand == null ? null : new Monatsbilanz(MONAT,
					imMonat.signum() > 0 ? imMonat : BigDecimal.ZERO,
					imMonat.signum() > 0 ? BigDecimal.ZERO : imMonat.negate());
			var auswertung = new Kontoauswertung(werte, kontostand == null ? 0 : 1, null, null, null, monat);
			return Finanzuebersicht.Eintrag.aus(name, name, kontotyp, waehrung, auswertung, tageOhneNeuenAuszug,
					umrechnung);
		}

	}

	private static Konto mit(String name, Kontotyp kontotyp, @Nullable String kontostand) {
		return new Konto(name, kontotyp, Waehrung.EUR, kontostand == null ? null : new BigDecimal(kontostand), null,
				null, BigDecimal.ZERO);
	}

	private static Finanzuebersicht<String> uebersicht(Konto... konten) {
		Umrechnung umrechnung = umrechnung();
		return Finanzuebersicht.aus(Arrays.stream(konten).map(konto -> konto.eintrag(umrechnung)).toList(),
				umrechnung);
	}

	private static Betrag eur(String wert) {
		return new Betrag(new BigDecimal(wert), Waehrung.EUR);
	}

	private static List<String> startseite(Finanzuebersicht<String> uebersicht) {
		return uebersicht.startseite().stream().map(Finanzuebersicht.Eintrag::konto).toList();
	}

	@Nested
	class Summen {

		@Test
		void ohneKonten() {
			var uebersicht = uebersicht();

			assertThat(uebersicht).isEqualTo(new Finanzuebersicht<String>(null, null, null, null, null, List.of(),
					null, false, false, false, null, List.of()));
		}

		/** FÜ-8: Ohne Buchungen zählt ein Konto nicht, ohne ein Konto mit Buchungen gibt es keinen Gesamtsaldo. */
		@Test
		void nurKontenOhneBuchungen() {
			var uebersicht = uebersicht(mit("Haushaltskonto", Kontotyp.GIROKONTO, null));

			assertThat(uebersicht.gesamtsaldo()).isNull();
			assertThat(uebersicht.girokonten()).isNull();
			assertThat(uebersicht.erspartes()).isNull();
			assertThat(uebersicht.kontenOhneBuchungen()).isTrue();
			assertThat(startseite(uebersicht)).containsExactly("Haushaltskonto");
		}

		@Test
		void gesamtsaldoGirokontenUndErspartes() {
			var uebersicht = uebersicht(mit("Haushaltskonto", Kontotyp.GIROKONTO, "1000.00"),
					mit("Rücklagen", Kontotyp.TAGESGELD, "500.00"), mit("Anlage", Kontotyp.FESTGELD, "2000.00"),
					mit("Bausparen", Kontotyp.SPARKONTO, "250.50"), mit("Neu", Kontotyp.GIROKONTO, null));

			assertThat(uebersicht.gesamtsaldo()).isEqualTo(eur("3750.50"));
			assertThat(uebersicht.girokonten()).isEqualTo(eur("1000.00"));
			assertThat(uebersicht.erspartes()).isEqualTo(eur("2750.50"));
			assertThat(uebersicht.kontenOhneBuchungen()).isTrue();
			assertThat(uebersicht.umgerechnet()).isFalse();
			assertThat(uebersicht.kursVom()).isNull();
		}

		@Test
		void ohneGirokontoNull() {
			var uebersicht = uebersicht(mit("Rücklagen", Kontotyp.TAGESGELD, "500.00"));

			assertThat(uebersicht.girokonten()).isEqualTo(eur("0.00"));
			assertThat(uebersicht.erspartes()).isEqualTo(eur("500.00"));
		}

		/** FÜ-6, FÜ-13: mit dem heutigen Kurs, erst die Summe gerundet. */
		@Test
		void fremdwaehrungUmgerechnet() {
			var uebersicht = uebersicht(mit("Haushaltskonto", Kontotyp.GIROKONTO, "100.00"),
					mit("Dollar", Kontotyp.GIROKONTO, "10.05").inWaehrung(Waehrung.USD));

			assertThat(uebersicht.gesamtsaldo()).isEqualTo(eur("109.05"));
			assertThat(uebersicht.umgerechnet()).isTrue();
			assertThat(uebersicht.unvollstaendig()).isFalse();
			assertThat(uebersicht.kursVom()).isEqualTo(KURSTAG);
		}

		/** FÜ-13, ADR 0033: Ohne Kurs fehlt das Konto in der Summe. */
		@Test
		void ohneKursFehltDasKonto() {
			var uebersicht = uebersicht(mit("Haushaltskonto", Kontotyp.GIROKONTO, "100.00"),
					mit("Franken", Kontotyp.TAGESGELD, "50.00").inWaehrung(Waehrung.CHF));

			assertThat(uebersicht.gesamtsaldo()).isEqualTo(eur("100.00"));
			assertThat(uebersicht.erspartes()).isEqualTo(eur("0.00"));
			assertThat(uebersicht.unvollstaendig()).isTrue();
			assertThat(uebersicht.umgerechnet()).isFalse();
		}

		/** FÜ-4: erst ab zwei Konten mit Buchungen. */
		@Test
		void zwischensummeAbZweiKontenMitBuchungen() {
			Umrechnung umrechnung = umrechnung();
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "100.00").eintrag(umrechnung);
			var leer = mit("Neu", Kontotyp.GIROKONTO, null).eintrag(umrechnung);
			var dollar = mit("Dollar", Kontotyp.GIROKONTO, "10.00").inWaehrung(Waehrung.USD).eintrag(umrechnung);

			assertThat(Finanzuebersicht.zwischensumme(List.of(giro, leer), umrechnung)).isNull();
			assertThat(Finanzuebersicht.zwischensumme(List.of(giro, leer, dollar), umrechnung))
					.isEqualTo(eur("109.00"));
		}

		@Test
		void aeltesterStandNurBeiVerschiedenenStaenden() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").mitStand("2026-12-18");
			var notgroschen = mit("Notgroschen", Kontotyp.TAGESGELD, "1.00").mitStand("2026-09-10");
			var vonHand = mit("Bargeld", Kontotyp.GIROKONTO, "1.00");

			assertThat(uebersicht(giro, vonHand).aeltesterStand()).isNull();
			assertThat(uebersicht(giro, mit("Zweites", Kontotyp.GIROKONTO, "1.00").mitStand("2026-12-18"))
					.aeltesterStand()).isNull();
			assertThat(uebersicht(giro, notgroschen, vonHand).aeltesterStand())
					.isEqualTo(new Finanzuebersicht.AeltesterStand<>("Notgroschen", LocalDate.parse("2026-09-10")));
		}

	}

	@Nested
	class Veraenderung {

		/** Im laufenden Monat, wie auf der Seite jedes Kontos. */
		@Test
		void laufenderMonatAllerKonten() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").imMonat("-30");
			var tagesgeld = mit("Rücklagen", Kontotyp.TAGESGELD, "1.00").imMonat("50");

			var uebersicht = uebersicht(giro, tagesgeld);

			assertThat(uebersicht.veraenderungMonat()).isEqualTo(MONAT);
			assertThat(uebersicht.veraenderung()).isEqualTo(eur("20.00"));
			assertThat(uebersicht.ausgelassene()).isEmpty();
		}

		/**
		 * Ausgelassen, je mit Grund: Festgeld und Konten mit Hinweis auf einen alten Auszug. Konten nur mit Buchungen von
		 * Hand zählen mit, Konten ohne Buchungen ohnehin nicht.
		 */
		@Test
		void ausgelasseneKonten() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").imMonat("-30");
			var festgeld = mit("Anlage", Kontotyp.FESTGELD, "1.00").imMonat("7");
			var alt = mit("Notgroschen", Kontotyp.TAGESGELD, "1.00").imMonat("3").alt(104);
			var vonHand = mit("Bargeld", Kontotyp.GIROKONTO, "1.00").imMonat("12");
			var leer = mit("Leer", Kontotyp.GIROKONTO, null);

			var uebersicht = uebersicht(giro, festgeld, alt, vonHand, leer);

			assertThat(uebersicht.veraenderungMonat()).isEqualTo(MONAT);
			assertThat(uebersicht.veraenderung()).isEqualTo(eur("-18.00"));
			assertThat(uebersicht.ausgelassene()).containsExactly(
					new Finanzuebersicht.Ausgelassen<>("Anlage", Auslassungsgrund.FESTGELD),
					new Finanzuebersicht.Ausgelassen<>("Notgroschen", Auslassungsgrund.ALTER_AUSZUG));
		}

		/** Zählt kein Konto, fehlt der Betrag; Monat und Gründe bleiben für den Info-Text. */
		@Test
		void keinKontoZaehlt() {
			var uebersicht = uebersicht(mit("Anlage", Kontotyp.FESTGELD, "1.00").imMonat("7"));

			assertThat(uebersicht.veraenderung()).isNull();
			assertThat(uebersicht.veraenderungMonat()).isEqualTo(MONAT);
			assertThat(uebersicht.ausgelassene())
					.containsExactly(new Finanzuebersicht.Ausgelassen<>("Anlage", Auslassungsgrund.FESTGELD));
		}

		/** Auch die Veränderung mit dem heutigen Kurs; ohne Kurs fehlt das Konto. */
		@Test
		void fremdwaehrungUndOhneKurs() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").imMonat("100");
			var dollar = mit("Dollar", Kontotyp.GIROKONTO, "1.00").inWaehrung(Waehrung.USD).imMonat("-10.01");
			var franken = mit("Franken", Kontotyp.GIROKONTO, "-1.00").inWaehrung(Waehrung.CHF).imMonat("40");

			var uebersicht = uebersicht(giro, dollar, franken);

			assertThat(uebersicht.veraenderung()).isEqualTo(eur("90.99"));
			assertThat(uebersicht.ausgelassene()).isEmpty();
			assertThat(uebersicht.umgerechnet()).isTrue();
			assertThat(uebersicht.unvollstaendig()).isTrue();
		}

	}

	/** ST-2 */
	@Nested
	class Startseite {

		@Test
		void reihenfolge() {
			var uebersicht = uebersicht(
					mit("Viel", Kontotyp.TAGESGELD, "9000.00"),
					mit("Leer", Kontotyp.GIROKONTO, null),
					mit("Wenig", Kontotyp.GIROKONTO, "10.00"),
					mit("Etwas im Minus", Kontotyp.GIROKONTO, "-5.00"),
					mit("Alt", Kontotyp.TAGESGELD, "1.00").alt(104),
					mit("Sehr alt", Kontotyp.GIROKONTO, "1.00").alt(200),
					mit("Tief im Minus", Kontotyp.GIROKONTO, "-500.00"));

			assertThat(startseite(uebersicht))
					.containsExactly("Sehr alt", "Alt", "Tief im Minus", "Etwas im Minus", "Viel", "Wenig");
		}

		@Test
		void hoechsteKontostaendeUmgerechnetOhneKursZuletzt() {
			var uebersicht = uebersicht(
					mit("Leer", Kontotyp.GIROKONTO, null),
					mit("Franken", Kontotyp.TAGESGELD, "99999.00").inWaehrung(Waehrung.CHF),
					mit("Dollar", Kontotyp.TAGESGELD, "1000.00").inWaehrung(Waehrung.USD),
					mit("Euro", Kontotyp.GIROKONTO, "950.00"),
					mit("Gleich B", Kontotyp.GIROKONTO, "10.00"),
					mit("Gleich A", Kontotyp.GIROKONTO, "10.00"));

			assertThat(startseite(uebersicht))
					.containsExactly("Euro", "Dollar", "Gleich A", "Gleich B", "Franken", "Leer");
		}

	}

	/** FÜ-7 */
	@Nested
	class HinweisAufAltenAuszug {

		private static final LocalDate HEUTE = LocalDate.parse("2026-12-28");

		@Test
		void girokontoNach35Tagen() {
			assertThat(Kontotyp.GIROKONTO.tageOhneNeuenAuszug(HEUTE.minusDays(35), HEUTE)).isNull();
			assertThat(Kontotyp.GIROKONTO.tageOhneNeuenAuszug(HEUTE.minusDays(36), HEUTE)).isEqualTo(36);
		}

		@Test
		void tagesgeldUndSparkontoNach100Tagen() {
			assertThat(Kontotyp.TAGESGELD.tageOhneNeuenAuszug(HEUTE.minusDays(100), HEUTE)).isNull();
			assertThat(Kontotyp.TAGESGELD.tageOhneNeuenAuszug(HEUTE.minusDays(104), HEUTE)).isEqualTo(104);
			assertThat(Kontotyp.SPARKONTO.tageOhneNeuenAuszug(HEUTE.minusDays(101), HEUTE)).isEqualTo(101);
		}

		@Test
		void festgeldNie() {
			assertThat(Kontotyp.FESTGELD.tageOhneNeuenAuszug(HEUTE.minusYears(3), HEUTE)).isNull();
		}

		@Test
		void ohneAuszugKeinHinweis() {
			assertThat(Kontotyp.GIROKONTO.tageOhneNeuenAuszug(null, HEUTE)).isNull();
		}

	}

}
