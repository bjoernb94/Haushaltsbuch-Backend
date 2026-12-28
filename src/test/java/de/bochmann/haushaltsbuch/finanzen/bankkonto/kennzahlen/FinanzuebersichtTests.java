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
import java.util.ArrayList;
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

	/** Ein Konto für die Tests, aufgebaut mit {@link #mit}. */
	private record Konto(String name, Kontotyp kontotyp, Waehrung waehrung, @Nullable BigDecimal kontostand,
			@Nullable LocalDate stand, @Nullable Integer tageOhneNeuenAuszug, List<Monatsbilanz> monate) {

		Konto mitStand(String stand) {
			return new Konto(name, kontotyp, waehrung, kontostand, LocalDate.parse(stand), tageOhneNeuenAuszug, monate);
		}

		Konto inWaehrung(Waehrung andere) {
			return new Konto(name, kontotyp, andere, kontostand, stand, tageOhneNeuenAuszug, monate);
		}

		Konto alt(int tage) {
			return new Konto(name, kontotyp, waehrung, kontostand, stand, tage, monate);
		}

		/** Je Monat die Veränderung, positiv als Einnahme, sonst als Ausgabe; die Auszüge reichen vom ersten bis zum letzten Monat. */
		Konto abgedeckt(String... monateUndBetraege) {
			List<Monatsbilanz> liste = new ArrayList<>();
			for (int i = 0; i < monateUndBetraege.length; i += 2) {
				BigDecimal betrag = new BigDecimal(monateUndBetraege[i + 1]);
				liste.add(new Monatsbilanz(YearMonth.parse(monateUndBetraege[i]),
						betrag.signum() > 0 ? betrag : BigDecimal.ZERO, betrag.signum() > 0 ? BigDecimal.ZERO : betrag.negate()));
			}
			LocalDate letzterTag = liste.isEmpty() ? stand : liste.getLast().monat().atEndOfMonth();
			return new Konto(name, kontotyp, waehrung, kontostand, stand == null ? letzterTag : stand,
					tageOhneNeuenAuszug, liste);
		}

		Finanzuebersicht.Eintrag<String> eintrag(Umrechnung umrechnung) {
			List<Auszugszeitraum> zeitraeume = stand == null ? List.of()
					: List.of(new Auszugszeitraum(monate.isEmpty() ? stand : monate.getFirst().monat().atDay(1),
							stand));
			var werte = new Kontowerte(kontostand, stand, 0, null, null, null, zeitraeume, List.of(), List.of());
			var auswertung = new Kontoauswertung(werte, kontostand == null ? 0 : 1, null, null, null, monate);
			return Finanzuebersicht.Eintrag.aus(name, name, kontotyp, waehrung, auswertung, tageOhneNeuenAuszug,
					umrechnung);
		}

	}

	private static Konto mit(String name, Kontotyp kontotyp, @Nullable String kontostand) {
		return new Konto(name, kontotyp, Waehrung.EUR, kontostand == null ? null : new BigDecimal(kontostand), null,
				null, List.of());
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

		@Test
		void letzterMonatAllerKonten() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").abgedeckt("2026-10", "100", "2026-11", "-30");
			var tagesgeld = mit("Rücklagen", Kontotyp.TAGESGELD, "1.00").abgedeckt("2026-10", "5", "2026-11", "50");

			var uebersicht = uebersicht(giro, tagesgeld);

			assertThat(uebersicht.veraenderungMonat()).isEqualTo(YearMonth.parse("2026-11"));
			assertThat(uebersicht.veraenderung()).isEqualTo(eur("20.00"));
			assertThat(uebersicht.ausgelassene()).isEmpty();
		}

		/**
		 * Ausgelassen, je mit Grund: Festgeld, Konten mit Hinweis auf einen alten Auszug, Konten ohne Auszug und solche,
		 * deren Auszüge den Monat nicht ganz abdecken (erst später oder noch keinen ganzen Monat); Konten ohne Buchungen
		 * zählen ohnehin nicht.
		 */
		@Test
		void ausgelasseneKonten() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").abgedeckt("2026-10", "100", "2026-11", "-30");
			var festgeld = mit("Anlage", Kontotyp.FESTGELD, "1.00").abgedeckt("2026-11", "7");
			var alt = mit("Notgroschen", Kontotyp.TAGESGELD, "1.00").abgedeckt("2026-08", "3").alt(104);
			var vonHand = mit("Bargeld", Kontotyp.GIROKONTO, "1.00");
			var spaeter = mit("Neues Konto", Kontotyp.GIROKONTO, "1.00").abgedeckt("2026-12", "9");
			var ohneMonat = mit("Erste CSV", Kontotyp.GIROKONTO, "1.00").mitStand("2026-12-20");
			var leer = mit("Leer", Kontotyp.GIROKONTO, null);

			var uebersicht = uebersicht(giro, festgeld, alt, vonHand, spaeter, ohneMonat, leer);

			assertThat(uebersicht.veraenderungMonat()).isEqualTo(YearMonth.parse("2026-11"));
			assertThat(uebersicht.veraenderung()).isEqualTo(eur("-30.00"));
			assertThat(uebersicht.ausgelassene()).containsExactly(
					new Finanzuebersicht.Ausgelassen<>("Anlage", Auslassungsgrund.FESTGELD),
					new Finanzuebersicht.Ausgelassen<>("Notgroschen", Auslassungsgrund.ALTER_AUSZUG),
					new Finanzuebersicht.Ausgelassen<>("Bargeld", Auslassungsgrund.OHNE_KONTOAUSZUG),
					new Finanzuebersicht.Ausgelassen<>("Neues Konto", Auslassungsgrund.MONAT_NICHT_ABGEDECKT),
					new Finanzuebersicht.Ausgelassen<>("Erste CSV", Auslassungsgrund.MONAT_NICHT_ABGEDECKT));
		}

		/** Fehlt einem Konto ein Monat, gilt der letzte, den alle haben. */
		@Test
		void lueckeFuehrtZuFruehseremMonat() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").abgedeckt("2026-09", "10", "2026-10", "20");
			var tagesgeld = mit("Rücklagen", Kontotyp.TAGESGELD, "1.00").abgedeckt("2026-09", "1", "2026-11", "2");

			var uebersicht = uebersicht(giro, tagesgeld);

			assertThat(uebersicht.veraenderungMonat()).isEqualTo(YearMonth.parse("2026-09"));
			assertThat(uebersicht.veraenderung()).isEqualTo(eur("11.00"));
		}

		@Test
		void ohneAbgedecktenMonat() {
			var uebersicht = uebersicht(mit("Bargeld", Kontotyp.GIROKONTO, "1.00"),
					mit("Anlage", Kontotyp.FESTGELD, "1.00").abgedeckt("2026-11", "7"));

			assertThat(uebersicht.veraenderung()).isNull();
			assertThat(uebersicht.veraenderungMonat()).isNull();
			assertThat(uebersicht.ausgelassene()).isEmpty();
		}

		/** Auch die Veränderung mit dem heutigen Kurs; ohne Kurs fehlt das Konto. */
		@Test
		void fremdwaehrungUndOhneKurs() {
			var giro = mit("Haushaltskonto", Kontotyp.GIROKONTO, "1.00").abgedeckt("2026-11", "100");
			var dollar = mit("Dollar", Kontotyp.GIROKONTO, "1.00").inWaehrung(Waehrung.USD)
					.abgedeckt("2026-11", "-10.01");
			var franken = mit("Franken", Kontotyp.GIROKONTO, "-1.00").inWaehrung(Waehrung.CHF)
					.abgedeckt("2026-11", "40");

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

			assertThat(startseite(uebersicht)).containsExactly("Sehr alt", "Alt", "Tief im Minus", "Etwas im Minus");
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

			assertThat(startseite(uebersicht)).containsExactly("Euro", "Dollar", "Gleich A", "Gleich B");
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
