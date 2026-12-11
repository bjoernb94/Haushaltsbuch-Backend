package de.bochmann.haushaltsbuch.vertraege.berechnung.uebersicht;

import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Berechnungsgrundlage;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragsberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Anteil;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Einmalkosten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsdaten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisliste;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisprognose;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Kurs;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.IntStream;

import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.geld;
import static de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Testvertraege.d;
import static de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Testvertraege.gekuendigt;
import static de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Testvertraege.mit;
import static de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Testvertraege.vertrag;
import static org.assertj.core.api.Assertions.assertThat;

/** Stichtag ist der 01.11.2026; jeder Vertrag hat einen Preis ab seinem Beginn. */
class VertragsuebersichtTests {

	private static final int JAHR = 2026;

	private static final LocalDate HEUTE = LocalDate.of(JAHR, 11, 1);

	private final Vertragsberechnung berechnung = new Vertragsberechnung(HEUTE);

	/** Ohne Fremdwährung wird nie ein Kurs gefragt. */
	private static final Vertragsuebersicht.Kurse KEINE_KURSE = (waehrung, tag) -> {
		throw new AssertionError("Kein Kurs erwartet: " + waehrung + " am " + tag);
	};

	private static Betrag euro(String wert) {
		return new Betrag(geld(wert), Waehrung.EUR);
	}

	private Vertragsuebersicht.Eintrag<String> eintrag(String name, Waehrung waehrung, Vertragsdaten daten,
			BigDecimal preis, Anteil anteil, List<Einmalkosten> einmalkosten) {
		var grundlage = new Berechnungsgrundlage(daten, new Preisliste(List.of(new Preis(daten.beginn(), preis))),
				new Preisprognose(null, null, null, waehrung.nachkommastellen()), anteil, einmalkosten);
		return new Vertragsuebersicht.Eintrag<>(name, waehrung, grundlage, berechnung.werte(grundlage));
	}

	private Vertragsuebersicht.Eintrag<String> eintrag(String name, Vertragsdaten daten, BigDecimal preis, Anteil anteil,
			List<Einmalkosten> einmalkosten) {
		return eintrag(name, Waehrung.EUR, daten, preis, anteil, einmalkosten);
	}

	private Vertragsuebersicht.Eintrag<String> eintrag(String name, Vertragsdaten daten, BigDecimal preis) {
		return eintrag(name, daten, preis, Anteil.GANZ, List.of());
	}

	private static Vertragsuebersicht<String> inEuro(List<Vertragsuebersicht.Eintrag<String>> vertraege) {
		return Vertragsuebersicht.aus(vertraege, HEUTE, Waehrung.EUR, KEINE_KURSE);
	}

	/**
	 * Laufende zählen pro Monat, im Jahr auch noch nicht begonnene und beendete mit Abbuchungen im Jahr; Einmalkosten
	 * auch von beendeten.
	 */
	@Test
	void summen() {
		var vertraege = List.of(
				// 12 Abbuchungen zu 10 €
				eintrag("laufend", vertrag(), geld("10.00")),
				// beginnt am 01.12.: eine Abbuchung im Jahr, zählt nicht pro Monat
				eintrag("spaeter", mit(Zahlweise.MONATLICH, "2026-12-01", null, null, null), geld("20.00")),
				// beendet zum 31.03.: drei Abbuchungen, dazu Einmalkosten im Februar
				eintrag("beendet", gekuendigt("2025-11-15", "2026-03-31"), geld("10.00"), Anteil.GANZ,
						List.of(new Einmalkosten(d("2026-02-01"), geld("25.00")),
								new Einmalkosten(d("2025-12-01"), geld("99.00")))));

		var uebersicht = inEuro(vertraege);

		assertThat(uebersicht.laufendeVertraege()).isEqualTo(1);
		assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("10.00"));
		assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("170.00"));
		assertThat(uebersicht.einmalkostenImJahr()).isEqualTo(euro("25.00"));
		assertThat(uebersicht.umgerechnet()).isFalse();
		assertThat(uebersicht.unvollstaendig()).isFalse();
		assertThat(uebersicht.kursVom()).isNull();
		assertThat(uebersicht.kostenImJahrMitPrognose()).isFalse();
		assertThat(uebersicht.hatAnteile()).isFalse();
		assertThat(uebersicht.hatNichtBegonnene()).isTrue();
	}

	/** Geteilte Verträge zählen nur mit dem eigenen Anteil, auch bei den Einmalkosten. */
	@Test
	void nurDerEigeneAnteil() {
		var haelfte = Anteil.aus(new BigDecimal("50"));
		var vertraege = List.of(eintrag("geteilt", vertrag(), geld("10.00"), haelfte,
				List.of(new Einmalkosten(d("2026-03-01"), geld("25.00")))));

		var uebersicht = inEuro(vertraege);

		assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("5.00"));
		assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("60.00"));
		assertThat(uebersicht.einmalkostenImJahr()).isEqualTo(euro("12.50"));
		assertThat(uebersicht.hatAnteile()).isTrue();
		assertThat(uebersicht.hatNichtBegonnene()).isFalse();
	}

	/** Die ersten fünf mit „kündigen bis“, in der Reihenfolge der Liste; andere Arten zählen nicht. */
	@Test
	void naechsteKuendigungsfristen() {
		List<Vertragsuebersicht.Eintrag<String>> vertraege = new ArrayList<>();
		vertraege.add(eintrag("ohneLaufzeit", vertrag(), geld("10.00")));
		IntStream.rangeClosed(1, 6).forEach(i -> vertraege.add(eintrag("frist" + i,
				mit(Zahlweise.MONATLICH, "2025-11-15", "2027-03-31", Verlaengerung.ZWOELF_MONATE, 1), geld("10.00"))));

		var uebersicht = inEuro(vertraege);

		assertThat(uebersicht.naechsteKuendigungsfristen())
				.containsExactly("frist1", "frist2", "frist3", "frist4", "frist5");
	}

	/** Die Summen sind nie leer, sondern 0 in der Haushaltswährung. */
	@Test
	void ohneVertraegeNull() {
		var uebersicht = Vertragsuebersicht.<String>aus(List.of(), HEUTE, Waehrung.ISK, KEINE_KURSE);

		assertThat(uebersicht).isEqualTo(new Vertragsuebersicht<String>(0, new Betrag(geld("0"), Waehrung.ISK),
				new Betrag(geld("0"), Waehrung.ISK), false, new Betrag(geld("0"), Waehrung.ISK), false, false, null,
				false, false, List.of()));
	}

	/**
	 * Verträge in einer anderen Währung als der des Haushalts. Die Kurse sind die Attrappe einer
	 * {@code Kursreihe}: der letzte bis zum Tag, also für künftige Tage der neueste (vom 30.10.2026).
	 */
	@Nested
	class Umrechnung {

		/** USD → EUR: im ersten Halbjahr 0,90, ab Juli 0,80; GBP → EUR 1,20. */
		private final Map<Waehrung, TreeMap<LocalDate, BigDecimal>> kurse = Map.of(
				Waehrung.USD, new TreeMap<>(Map.of(
						d("2025-12-31"), new BigDecimal("0.90"),
						d("2026-06-30"), new BigDecimal("0.80"),
						d("2026-10-30"), new BigDecimal("0.80"))),
				Waehrung.GBP, new TreeMap<>(Map.of(d("2025-12-31"), new BigDecimal("1.20"))));

		/** Fragen je Währung und Tag, um zu sehen, mit welchem Tag umgerechnet wurde. */
		private final List<String> gefragt = new ArrayList<>();

		private final Vertragsuebersicht.Kurse attrappe = (waehrung, tag) -> {
			gefragt.add(waehrung + " " + tag);
			var reihe = kurse.get(waehrung);
			return Optional.ofNullable(reihe == null ? null : reihe.floorEntry(tag))
					.map(kurs -> new Kurs(kurs.getKey(), kurs.getValue()));
		};

		private Vertragsuebersicht<String> inEuro(List<Vertragsuebersicht.Eintrag<String>> vertraege) {
			return Vertragsuebersicht.aus(vertraege, HEUTE, Waehrung.EUR, attrappe);
		}

		/**
		 * 11 USD monatlich ab 15.11.2025: pro Monat mit dem neuesten Kurs, im Jahr jede Abbuchung mit dem Kurs ihres
		 * Tages (6 × 11 × 0,90 + 6 × 11 × 0,80), die im November und Dezember mit dem neuesten.
		 */
		@Test
		void jedeAbbuchungMitDemKursIhresTages() {
			var uebersicht = inEuro(List.of(eintrag("usd", Waehrung.USD, vertrag(), geld("11.00"), Anteil.GANZ,
					List.of())));

			assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("8.80"));
			assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("112.20"));
			assertThat(uebersicht.umgerechnet()).isTrue();
			assertThat(uebersicht.unvollstaendig()).isFalse();
			assertThat(uebersicht.kursVom()).isEqualTo(d("2026-10-30"));
			assertThat(gefragt).contains("USD 2026-01-15", "USD 2026-06-15", "USD 2026-07-15", "USD 2026-12-15",
					"USD 2026-11-01");
		}

		/** Einmalkosten mit dem Kurs ihrer Fälligkeit, mit dem eigenen Anteil; Euro-Verträge zählen unverändert dazu. */
		@Test
		void einmalkostenUndAnteil() {
			var uebersicht = inEuro(List.of(
					eintrag("usd", Waehrung.USD, vertrag(), geld("11.00"), Anteil.aus(new BigDecimal("50")),
							List.of(new Einmalkosten(d("2026-03-01"), geld("100.00")),
									new Einmalkosten(d("2026-08-01"), geld("100.00")))),
					eintrag("euro", vertrag(), geld("10.00"), Anteil.GANZ,
							List.of(new Einmalkosten(d("2026-02-01"), geld("5.00"))))));

			assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("14.40"));
			assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("176.10"));
			// (100 × 0,90 + 100 × 0,80) × 50 % + 5
			assertThat(uebersicht.einmalkostenImJahr()).isEqualTo(euro("90.00"));
		}

		/**
		 * Ohne Kurs fehlt der Vertrag ganz in der Summe, und sie ist als unvollständig markiert; was sich umrechnen
		 * ließ, zählt.
		 */
		@Test
		void ohneKursFehltDerVertrag() {
			var uebersicht = inEuro(List.of(
					eintrag("chf", Waehrung.CHF, vertrag(), geld("10.00"), Anteil.GANZ, List.of()),
					eintrag("gbp", Waehrung.GBP, vertrag(), geld("10.00"), Anteil.GANZ, List.of()),
					eintrag("euro", vertrag(), geld("10.00"))));

			assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("22.00"));
			assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("264.00"));
			assertThat(uebersicht.umgerechnet()).isTrue();
			assertThat(uebersicht.unvollstaendig()).isTrue();
			assertThat(uebersicht.kursVom()).isEqualTo(d("2025-12-31"));
		}

		/** Fehlt nur ein Kurs eines Vertrags, fehlt er ganz; seine übrigen Kurse zählen auch nicht für {@code kursVom}. */
		@Test
		void einFehlenderKursReicht() {
			kurse.get(Waehrung.USD).clear();
			kurse.get(Waehrung.USD).put(d("2026-03-01"), new BigDecimal("0.90"));

			var uebersicht = inEuro(List.of(eintrag("usd", Waehrung.USD, vertrag(), geld("11.00"), Anteil.GANZ,
					List.of())));

			assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("9.90"));
			assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("0.00"));
			assertThat(uebersicht.unvollstaendig()).isTrue();
			assertThat(uebersicht.kursVom()).isEqualTo(d("2026-03-01"));
		}

		/**
		 * Ein Haushalt in ISK: Summen ohne Nachkommastellen, erst die Summe gerundet. 10 EUR monatlich zu je 150,4
		 * ISK sind im Jahr 18048, im Monat 1504.
		 */
		@Test
		void haushaltswaehrungOhneNachkommastellen() {
			var uebersicht = Vertragsuebersicht.aus(List.of(eintrag("euro", vertrag(), geld("10.00"))), HEUTE,
					Waehrung.ISK, (waehrung, tag) -> Optional.of(new Kurs(d("2026-10-30"), new BigDecimal("150.4"))));

			assertThat(uebersicht.kostenProMonat()).isEqualTo(new Betrag(geld("1504"), Waehrung.ISK));
			assertThat(uebersicht.kostenImJahr()).isEqualTo(new Betrag(geld("18048"), Waehrung.ISK));
			assertThat(uebersicht.umgerechnet()).isTrue();
		}

		/** In der Haushaltswährung wird nichts umgerechnet, auch wenn sie nicht EUR ist. */
		@Test
		void inDerHaushaltswaehrungOhneKurs() {
			var uebersicht = Vertragsuebersicht.aus(
					List.of(eintrag("usd", Waehrung.USD, vertrag(), geld("11.00"), Anteil.GANZ, List.of())), HEUTE,
					Waehrung.USD, KEINE_KURSE);

			assertThat(uebersicht.kostenProMonat()).isEqualTo(new Betrag(geld("11.00"), Waehrung.USD));
			assertThat(uebersicht.umgerechnet()).isFalse();
			assertThat(uebersicht.kursVom()).isNull();
		}

	}

}
