package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltAbfrage;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigungsart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Monate;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsstatus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Anzeigezeile;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisaenderung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisaenderungsart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preispunkt;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preispunktart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preiszeilenart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Prognosepreis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import de.bochmann.haushaltsbuch.vertraege.vertrag.VertragRepository;
import de.bochmann.haushaltsbuch.vertraege.vertrag.Zahlungsweg;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragAnsicht;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragEinmalkostenAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragKategorieAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragPreisAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragPreissteigerungAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragsuebersichtAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauAnfrage;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauEinmalkosten;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauPreis;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauPreisAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauPreissteigerung;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.euro;
import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.geld;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

@FachmodulTest
class VertragServiceTests {

	@Autowired
	private VertragService service;

	@Autowired
	private VertragAnsicht ansicht;

	@Autowired
	private VertragVorschauService vorschauService;

	@Autowired
	private VertragRepository repository;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private Clock clock;

	@Autowired
	private HaushaltAbfrage haushaltAbfrage;

	@Autowired
	private ApplicationEventPublisher ereignisse;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private TransactionOperations transaktion;

	private final UUID haushalt = UUID.randomUUID();

	/** Standardkategorie {@code VERSICHERUNG} im Katalog des Haushalts. */
	private UUID versicherung;

	/** Ein Haushalt in Euro mit Kategorienkatalog; die Abfrage ist ein Mock ({@code FachmodulTest}). */
	@BeforeEach
	void haushaltInEuro() {
		when(haushaltAbfrage.waehrungVon(haushalt)).thenReturn(Optional.of(Waehrung.EUR));
		TestKategorien.katalogAnlegen(ereignisse, transaktion, haushalt);
		versicherung = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.VERSICHERUNG);
	}

	static VertragAnfrage anfrage(UUID kategorieId) {
		return new VertragAnfrage("Musterversicherung AG", "Kfz-Versicherung", kategorieId, "KFZ-4711", "EUR",
				preis(LocalDate.of(2023, 1, 1), "586.80"),
				Zahlweise.JAEHRLICH, Zahlungsweg.LASTSCHRIFT, null, List.of(), null, null, true, true, "2023-01-01",
				"2023-12-31", Verlaengerung.ZWOELF_MONATE, 1, null, "Notiz");
	}

	/** Ein Datum wie in einer Anfrage, {@code null} als {@code null}. */
	static String iso(LocalDate datum) {
		return datum == null ? null : datum.toString();
	}

	/** Ein einziger Preis, gültig ab {@code beginn} (dem Vertragsbeginn). */
	static List<VertragPreisAnfrage> preis(LocalDate beginn, String wert) {
		return List.of(new VertragPreisAnfrage(iso(beginn), wert, null));
	}

	@Test
	void legtVertragImAktuellenHaushaltAn() {
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));

		assertThat(jdbc.sql("SELECT haushalt_id FROM vertrag WHERE id = ?").param(vertrag.id()).query(UUID.class).single())
				.isEqualTo(haushalt);
		assertThat(vertrag.kategorie().schluessel()).isEqualTo(KategorieSchluessel.VERSICHERUNG);
		assertThat(vertrag.version()).isZero();
		assertThat(vertrag.berechnet().kostenProMonat()).isEqualTo(geld("48.90"));
	}

	@Test
	void leertUnpassendeAngaben() {
		var rundfunk = new VertragAnfrage("Beitragsservice", null, versicherung, null, "EUR", preis(LocalDate.of(2020, 1, 1), "55.08"),
				Zahlweise.VIERTELJAEHRLICH, null, null, List.of(), null, null, true, false, "2020-01-01", null,
				Verlaengerung.MONATLICH, 3, null, null);

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(rundfunk));

		// Nicht kündbar: keine Verlängerung und Frist; der Beginn bleibt.
		assertThat(vertrag.verlaengerung()).isNull();
		assertThat(vertrag.kuendigungsfristMonate()).isNull();
		assertThat(vertrag.beginn()).isEqualTo(LocalDate.of(2020, 1, 1));
	}

	@Test
	void unbekannteKategorieUngueltig() {
		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(UUID.randomUUID()))))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, e -> {
					assertThat(e.getVerstoesse().getFirst().feld()).isEqualTo("kategorieId");
					assertThat(e.getVerstoesse().getFirst().code()).isEqualTo("Unbekannt");
				});
	}

	@Test
	void kategorieEinesAnderenHaushaltsUnbekannt() {
		UUID eigene = kategorie(haushalt);
		UUID fremde = kategorie(UUID.randomUUID());

		assertThat(HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(eigene))).kategorie().name())
				.isEqualTo("Eigene");
		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(fremde))))
				.isInstanceOf(UngueltigeEingabeException.class);
	}

	/** Der Katalog gilt für Verträge und Buchungen; eine Kategorie nur für Buchungen passt nicht. */
	@Test
	void kategorieNurFuerBuchungenUngueltig() {
		UUID lebensmittel = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.LEBENSMITTEL);

		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(lebensmittel))))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, e -> assertThat(e.getVerstoesse())
						.extracting(Verstoss::feld, Verstoss::code).containsExactly(tuple("kategorieId", "Unbekannt")));
	}

	/** Eine ausgeblendete Kategorie bekommt kein Vertrag neu; wer sie schon hat, behält sie beim Ändern. */
	@Test
	void ausgeblendeteKategorieNurWennSchonGesetzt() {
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushalt, "Alt");
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(ausgeblendet)));
		jdbc.sql("UPDATE kategorie SET ausgeblendet = true WHERE id = ?").param(ausgeblendet).update();

		var geaendert = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(),
				aenderung(vertrag.version(), anfrage(ausgeblendet))));

		assertThat(geaendert.kategorie().name()).isEqualTo("Alt");
		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(ausgeblendet))))
				.isInstanceOf(UngueltigeEingabeException.class);
	}

	/** Neue Standardkategorien für Verträge lassen sich schon speichern, auch wenn die heutige SPA sie nicht anbietet. */
	@Test
	void antwortMitKategorieAusDemKatalog() {
		UUID wohnen = TestKategorien.id(jdbc, haushalt, KategorieSchluessel.WOHNEN);

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(wohnen)));

		assertThat(vertrag.kategorie()).isEqualTo(new VertragKategorieAntwort(wohnen, KategorieSchluessel.WOHNEN, null,
				Kategoriefarbe.BRAUN));
		assertThat(jdbc.sql("SELECT kategorie_id FROM vertrag WHERE id = ?").param(vertrag.id()).query(UUID.class)
				.single()).isEqualTo(wohnen);
	}

	/** Die Liste holt die Kategorien aller Verträge mit einer Abfrage: Mit fünf Verträgen so viele wie mit einem. */
	@Test
	void listeHoltKategorienGesammelt() {
		HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));
		long mitEinem = abfragenDerListe();
		for (KategorieSchluessel schluessel : List.of(KategorieSchluessel.WOHNEN, KategorieSchluessel.FREIZEIT,
				KategorieSchluessel.VERSICHERUNG, KategorieSchluessel.SONSTIGES)) {
			UUID kategorie = TestKategorien.id(jdbc, haushalt, schluessel);
			HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(kategorie)));
		}

		assertThat(abfragenDerListe()).isEqualTo(mitEinem);
		assertThat(HaushaltKontext.fuer(haushalt, ansicht::auflisten)).extracting(v -> v.kategorie().schluessel())
				.containsOnly(KategorieSchluessel.VERSICHERUNG, KategorieSchluessel.WOHNEN, KategorieSchluessel.FREIZEIT,
						KategorieSchluessel.SONSTIGES);
	}

	private long abfragenDerListe() {
		Statistics statistik = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistik.clear();
		statistik.setStatisticsEnabled(true);
		try {
			HaushaltKontext.fuer(haushalt, ansicht::auflisten);
			return statistik.getPrepareStatementCount();
		}
		finally {
			statistik.setStatisticsEnabled(false);
		}
	}

	/** Die Standardkategorie {@code VERSICHERUNG} eines weiteren Haushalts, mit dessen Katalog. */
	private UUID versicherungIn(UUID anderer) {
		TestKategorien.katalogAnlegen(ereignisse, transaktion, anderer);
		return TestKategorien.id(jdbc, anderer, KategorieSchluessel.VERSICHERUNG);
	}

	@Test
	void listetNachDringlichkeitUndName() {
		LocalDate heute = LocalDate.now(clock);
		HaushaltKontext.fuer(haushalt, () -> {
			anlegen("Musterversicherung AG", "Hausratversicherung", Zahlweise.JAEHRLICH, true, heute.plusDays(300),
					Verlaengerung.ZWOELF_MONATE, 1, null);
			anlegen("Mobilfunk GmbH", "Handyvertrag", Zahlweise.MONATLICH, true, heute.plusDays(40), Verlaengerung.KEINE,
					null, null);
			anlegen("Musterversicherung AG", "Kfz-Versicherung", Zahlweise.JAEHRLICH, true, heute.plusDays(60),
					Verlaengerung.ZWOELF_MONATE, 1, null);
			anlegen("Streamingdienst", null, Zahlweise.MONATLICH, true, null, Verlaengerung.ZAHLUNGSINTERVALL, 0, null);
			anlegen("Beitragsservice", "Rundfunkbeitrag", Zahlweise.VIERTELJAEHRLICH, false, null, null, null, null);
			anlegen("Musterverlag", "Zeitschriften-Abo", Zahlweise.MONATLICH, true, null, Verlaengerung.MONATLICH, 1,
					heute.plusDays(20));
			anlegen("Altanbieter", null, Zahlweise.MONATLICH, true, null, Verlaengerung.MONATLICH, 1, heute.minusDays(1));
			// Ohne Vertragsende, gleich dringend: nach dem angezeigten Namen, ohne Groß-/Kleinschreibung.
			anlegen("verein b", null, Zahlweise.JAEHRLICH, true, null, Verlaengerung.KEINE, null, null);
			anlegen("Zeta GmbH", "Ärzteverband", Zahlweise.JAEHRLICH, true, null, Verlaengerung.KEINE, null, null);
			return null;
		});

		var liste = HaushaltKontext.fuer(haushalt, ansicht::auflisten);

		assertThat(liste).extracting(v -> v.bezeichnung() != null ? v.bezeichnung() : v.anbieter()).containsExactly(
				"Kfz-Versicherung", "Handyvertrag", "Hausratversicherung", "Streamingdienst", "Ärzteverband", "verein b",
				"Rundfunkbeitrag", "Zeitschriften-Abo", "Altanbieter");
		assertThat(liste).extracting(v -> v.berechnet().kuendigung().art()).containsExactly(Kuendigungsart.KUENDIGEN_BIS,
				Kuendigungsart.ENDET, Kuendigungsart.KUENDIGEN_BIS, Kuendigungsart.MONATLICH_KUENDBAR,
				Kuendigungsart.KEINE_LAUFZEIT, Kuendigungsart.KEINE_LAUFZEIT, Kuendigungsart.NICHT_KUENDBAR,
				Kuendigungsart.GEKUENDIGT, Kuendigungsart.BEENDET);
		assertThat(liste.getFirst().kategorie().schluessel()).isEqualTo(KategorieSchluessel.VERSICHERUNG);
	}

	@Test
	void listeOhneVertraegeLeer() {
		assertThat(HaushaltKontext.fuer(haushalt, ansicht::auflisten)).isEmpty();
	}

	@Test
	void listetNurVertraegeDesAktuellenHaushalts() {
		var eigener = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));
		UUID anderer = UUID.randomUUID();
		HaushaltKontext.fuer(anderer, () -> service.anlegen(anfrage(versicherungIn(anderer))));

		assertThat(HaushaltKontext.fuer(haushalt, ansicht::auflisten)).extracting(VertragAntwort::id)
				.containsExactly(eigener.id());
	}

	@Test
	void uebersichtZaehltLaufendeUndSummiertKosten() {
		LocalDate heute = LocalDate.now(clock);
		HaushaltKontext.fuer(haushalt, () -> {
			anlegen("Musterversicherung AG", "Kfz-Versicherung", Zahlweise.JAEHRLICH, true, heute.plusDays(60),
					Verlaengerung.ZWOELF_MONATE, 1, null);
			anlegen("Verein", null, Zahlweise.JAEHRLICH, true, null, Verlaengerung.KEINE, null, null);
			anlegen("Musterverlag", "Zeitschriften-Abo", Zahlweise.MONATLICH, true, null, Verlaengerung.MONATLICH, 1,
					heute.plusDays(20));
			anlegen("Altanbieter", null, Zahlweise.MONATLICH, true, null, Verlaengerung.MONATLICH, 1, heute.minusDays(1));
			return null;
		});

		var uebersicht = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);

		// Der beendete zählt nicht, der gekündigte bis zu seinem Ende schon.
		assertThat(uebersicht.laufendeVertraege()).isEqualTo(3);
		// Gerundet erst die Summe: 140 / 12 = 11,67, nicht 0,83 + 0,83 + 10,00 = 11,66.
		assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("11.67"));
	}

	/**
	 * Kosten im Jahr über laufende und im Jahr beendete Verträge; je mit festem Beginn, damit die Zahl der
	 * Abbuchungen nicht vom Testtag abhängt.
	 */
	@Test
	void uebersichtKostenImJahrMitImJahrBeendeten() {
		int jahr = LocalDate.now(clock).getYear();
		LocalDate januar = LocalDate.of(jahr, 1, 1);
		HaushaltKontext.fuer(haushalt, () -> {
			// Zwölfmal 10 €.
			service.anlegen(mit(anfrage(versicherung), preis(januar, "10.00"), Zahlweise.MONATLICH, januar, null));
			// Einmal 100 €, gekündigt zum 01.01.: ab dem 02.01. beendet, hat aber im Jahr gekostet.
			service.anlegen(mit(anfrage(versicherung), preis(januar, "100.00"), Zahlweise.JAEHRLICH, januar, januar));
			// Im Vorjahr beendet: zählt nicht.
			service.anlegen(mit(anfrage(versicherung), preis(januar.minusMonths(1), "1000.00"),
					Zahlweise.MONATLICH, januar.minusMonths(1),
					januar.minusDays(1)));
			return null;
		});

		var uebersicht = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);

		assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("220.00"));
		assertThat(uebersicht.jahr()).isEqualTo(jahr);
	}

	/** Monatlich 10 € ab {@code beginn}, Verlängerung um zwölf Monate ab Beginn mit einem Monat Frist. */
	private VertragAnfrage ab(String anbieter, LocalDate beginn, LocalDate gekuendigtZum) {
		return new VertragAnfrage(anbieter, null, versicherung, null, "EUR", preis(beginn, "10.00"), Zahlweise.MONATLICH, null, null,
				List.of(), null, null, true, true, iso(beginn), null, Verlaengerung.ZWOELF_MONATE, 1, iso(gekuendigtZum), null);
	}

	/**
	 * Noch nicht begonnene zählen nicht als laufend und nicht pro Monat, aber mit ihren Abbuchungen im Jahr und ihrer
	 * Kündigungsfrist; schon gekündigte stehen in der Liste bei den gekündigten; stornierte zählen gar nicht (#110).
	 */
	@Test
	void uebersichtMitNichtBegonnenenUndStornierten() {
		LocalDate heute = LocalDate.now(clock);
		LocalDate januar = LocalDate.of(heute.getYear(), 1, 1);
		var vertraege = HaushaltKontext.fuer(haushalt, () -> List.of(
				service.anlegen(ab("Laufend", januar, null)),
				service.anlegen(ab("Später", heute.plusDays(1), null)),
				service.anlegen(ab("Später gekündigt", heute.plusDays(1), heute.plusDays(100))),
				service.anlegen(ab("Storniert", heute.plusDays(10), heute.plusDays(9)))));
		var spaeter = vertraege.get(1);
		var spaeterGekuendigt = vertraege.get(2);
		var storniert = vertraege.get(3);

		var uebersicht = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);

		assertThat(spaeter.berechnet().status()).isEqualTo(Vertragsstatus.NICHT_BEGONNEN);
		assertThat(spaeter.berechnet().kuendigung().art()).isEqualTo(Kuendigungsart.KUENDIGEN_BIS);
		assertThat(spaeterGekuendigt.berechnet().status()).isEqualTo(Vertragsstatus.NICHT_BEGONNEN);
		assertThat(spaeterGekuendigt.berechnet().kuendigung()).isEqualTo(
				new Kuendigung(Kuendigungsart.GEKUENDIGT, null, heute.plusDays(100), 1, false));
		assertThat(storniert.berechnet().status()).isEqualTo(Vertragsstatus.STORNIERT);
		assertThat(storniert.berechnet().kuendigung().art()).isEqualTo(Kuendigungsart.STORNIERT);
		assertThat(storniert.berechnet().kostenImJahr()).isEqualTo(geld("0.00"));
		assertThat(storniert.berechnet().vertragsende()).isEqualTo(heute.plusDays(9));
		assertThat(uebersicht.laufendeVertraege()).isEqualTo(1);
		assertThat(uebersicht.kostenProMonat()).isEqualTo(euro("10.00"));
		assertThat(uebersicht.hatNichtBegonnene()).isTrue();
		assertThat(uebersicht.kostenImJahr()).isEqualTo(new Betrag(geld("120.00")
				.add(spaeter.berechnet().kostenImJahr()).add(spaeterGekuendigt.berechnet().kostenImJahr()), Waehrung.EUR));
		assertThat(uebersicht.naechsteKuendigungsfristen())
				.extracting(VertragsuebersichtAntwort.AnstehendeKuendigung::anbieter)
				.containsExactlyInAnyOrder("Laufend", "Später");
		// Der schon gekündigte steht bei den gekündigten (nach den Fristen), stornierte wie beendete am Ende.
		assertThat(HaushaltKontext.fuer(haushalt, ansicht::auflisten)).extracting(VertragAntwort::anbieter)
				.endsWith("Später gekündigt", "Storniert");
	}

	/** Mehrere Preise: sortiert, der heute gültige ist der Betrag, der nächste die angekündigte Änderung. */
	@Test
	void rechnetMitDemJeweilsGueltigenPreis() {
		LocalDate heute = LocalDate.now(clock);
		var preise = List.of(new VertragPreisAnfrage(iso(heute.plusDays(30)), "12.00", null),
				new VertragPreisAnfrage(iso(heute.minusYears(1)), "10.00", null),
				new VertragPreisAnfrage(iso(heute.minusDays(100)), "11.00", null));

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mit(anfrage(versicherung), preise,
				Zahlweise.MONATLICH, heute.minusYears(1), null)));

		assertThat(vertrag.preise()).extracting(VertragPreisAntwort::gueltigAb, VertragPreisAntwort::art)
				.containsExactly(tuple(heute.minusYears(1), Preiszeilenart.FRUEHER), tuple(heute.minusDays(100), Preiszeilenart.AKTUELL),
						tuple(heute.plusDays(30), Preiszeilenart.ANGEKUENDIGT));
		assertThat(vertrag.betrag()).isEqualTo(geld("11.00"));
		assertThat(vertrag.berechnet().kostenProMonat()).isEqualTo(geld("11.00"));
		assertThat(vertrag.berechnet().naechstePreisaenderung())
				.isEqualTo(new Preisaenderung(heute.plusDays(30), geld("12.00"), Preisaenderungsart.ANGEKUENDIGT));
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(vertrag.id()))).isEqualTo(vertrag);
	}

	@Test
	void vertragInDerZukunftHatDenErstenPreis() {
		LocalDate heute = LocalDate.now(clock);
		var preise = List.of(new VertragPreisAnfrage(iso(heute.plusMonths(2)), "20.00", null),
				new VertragPreisAnfrage(iso(heute.plusMonths(1)), "15.00", null));

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mit(anfrage(versicherung), preise,
				Zahlweise.MONATLICH, heute.plusMonths(1), null)));

		assertThat(vertrag.berechnet().status()).isEqualTo(Vertragsstatus.NICHT_BEGONNEN);
		assertThat(vertrag.betrag()).isEqualTo(geld("15.00"));
		assertThat(vertrag.preise()).extracting(VertragPreisAntwort::art)
				.containsExactly(Preiszeilenart.AKTUELL, Preiszeilenart.ANGEKUENDIGT);
		assertThat(vertrag.berechnet().naechstePreisaenderung().ab()).isEqualTo(heute.plusMonths(2));
	}

	/**
	 * Ein beendeter Vertrag hat den an seinem letzten Tag gültigen Preis (#104). Ein Preis nach dem Vertragsende würde
	 * nie gezahlt und ist ungültig (#188).
	 */
	@Test
	void beendeterVertragHatDenPreisAmLetztenTag() {
		LocalDate heute = LocalDate.now(clock);
		LocalDate ende = heute.minusDays(20);
		var preise = List.of(new VertragPreisAnfrage(iso(heute.minusMonths(3)), "10.00", null),
				new VertragPreisAnfrage(iso(ende), "12.00", null));

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mit(anfrage(versicherung), preise,
				Zahlweise.MONATLICH, heute.minusMonths(3), ende)));

		assertThat(vertrag.berechnet().status()).isEqualTo(Vertragsstatus.BEENDET);
		assertThat(vertrag.betrag()).isEqualTo(geld("12.00"));
		assertThat(vertrag.preise()).extracting(VertragPreisAntwort::art)
				.containsExactly(Preiszeilenart.FRUEHER, Preiszeilenart.AKTUELL);

		var danach = List.of(preise.getFirst(), new VertragPreisAnfrage(iso(ende.plusDays(1)), "12.00", null));
		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> service.anlegen(mit(anfrage(versicherung), danach,
				Zahlweise.MONATLICH, heute.minusMonths(3), ende))))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, e -> assertThat(e.getVerstoesse())
						.containsExactly(new Verstoss("preise[1].gueltigAb", "PreisNichtNachVertragsende",
								Map.of("vertragsende", ende))));
	}

	/** Dieselben Preise in anderer Reihenfolge sind keine Änderung. */
	@Test
	void preiseInAndererReihenfolgeBehaltenVersion() {
		LocalDate heute = LocalDate.now(clock);
		var a = new VertragPreisAnfrage(iso(heute.minusYears(1)), "10.00", null);
		var b = new VertragPreisAnfrage(iso(heute.plusDays(30)), "12.00", null);
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mit(anfrage(versicherung), List.of(a, b),
				Zahlweise.MONATLICH, heute.minusYears(1), null)));

		var gleich = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(), aenderung(0,
				mit(anfrage(versicherung), List.of(b, a), Zahlweise.MONATLICH, heute.minusYears(1), null))));
		var weniger = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(), aenderung(0,
				mit(anfrage(versicherung), List.of(a), Zahlweise.MONATLICH, heute.minusYears(1), null))));

		assertThat(gleich.version()).isZero();
		assertThat(weniger.version()).isEqualTo(1);
		assertThat(weniger.preise())
				.containsExactly(new VertragPreisAntwort(heute.minusYears(1), geld("10.00"), Preiszeilenart.AKTUELL, false));
		assertThat(weniger.berechnet().naechstePreisaenderung()).isNull();
	}

	/** {@code a} mit anderen Preisen, Zahlweise, Beginn und Kündigung. */
	private static VertragAnfrage mit(VertragAnfrage a, List<VertragPreisAnfrage> preise, Zahlweise zahlweise,
			LocalDate beginn, LocalDate gekuendigtZum) {
		// Ein Jahr Laufzeit ab dem neuen Beginn, wenn das alte Laufzeitende davor läge (LaufzeitendeNachBeginn).
		LocalDate bisher = a.laufzeitendeAlsDatum();
		LocalDate laufzeitende = bisher != null && bisher.isBefore(beginn) ? beginn.plusYears(1).minusDays(1) : bisher;
		return new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(), preise, zahlweise,
				a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(), a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(), iso(beginn), iso(laufzeitende), a.verlaengerung(),
				a.kuendigungsfristMonate(), iso(gekuendigtZum), a.notiz());
	}

	/** {@code a} mit eigenem Anteil in Prozent. */
	private static VertragAnfrage mitAnteil(VertragAnfrage a, String prozent) {
		return new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(), a.preise(),
				a.zahlweise(), a.zahlungsweg(), prozent,
				a.einmalkosten(), a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(), a.beginn(), a.laufzeitende(), a.verlaengerung(), a.kuendigungsfristMonate(),
				a.gekuendigtZum(), a.notiz());
	}

	/** Monatlich {@code wert} ab Jahresbeginn: zwölf Abbuchungen, unabhängig vom Testtag. */
	private VertragAnfrage monatlichImJahr(String wert) {
		LocalDate januar = LocalDate.of(LocalDate.now(clock).getYear(), 1, 1);
		return mit(anfrage(versicherung), preis(januar, wert), Zahlweise.MONATLICH, januar, null);
	}

	@Test
	void eigenerAnteilMit50Und33Komma3Prozent() {
		var haelfte = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitAnteil(monatlichImJahr("10.00"), "50")));
		var drittel = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitAnteil(monatlichImJahr("10.00"), "33.3")));

		assertThat(haelfte.anteilProzent()).isEqualTo(new BigDecimal("50.0"));
		assertThat(haelfte.berechnet().eigenerAnteil())
				.isEqualTo(new VertragAntwort.VertragEigenerAnteil(geld("5.00"), geld("5.00"), geld("60.00")));
		// 10 € × 33,3 % = 3,33 € je Abbuchung; 120 € × 33,3 % = 39,96 € im Jahr, ÷ 12 = 3,33 € im Monat.
		assertThat(drittel.berechnet().eigenerAnteil())
				.isEqualTo(new VertragAntwort.VertragEigenerAnteil(geld("3.33"), geld("3.33"), geld("39.96")));
		// Abgebucht wird weiter der volle Betrag.
		assertThat(drittel.betrag()).isEqualTo(geld("10.00"));
		assertThat(drittel.berechnet().kostenProMonat()).isEqualTo(geld("10.00"));
		assertThat(drittel.berechnet().kostenImJahr()).isEqualTo(geld("120.00"));
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(drittel.id()))).isEqualTo(drittel);
	}

	/**
	 * Jährlich 586,80 € (Artboard „Dein Anteil“): 50 % = 293,40 € je Abbuchung; 33,3 % = 195,40 € (195,4044), im
	 * Monat 16,28 € (16,2837), jeder Wert aus dem ungerundeten gerundet (ADR 0011).
	 */
	@Test
	void eigenerAnteilAmBetragJaehrlich() {
		LocalDate beginn = LocalDate.of(LocalDate.now(clock).getYear() - 1, 6, 1);
		var jaehrlich = mit(anfrage(versicherung), preis(beginn, "586.80"), Zahlweise.JAEHRLICH, beginn, null);

		var haelfte = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitAnteil(jaehrlich, "50")));
		var drittel = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitAnteil(jaehrlich, "33.3")));

		assertThat(haelfte.berechnet().eigenerAnteil())
				.isEqualTo(new VertragAntwort.VertragEigenerAnteil(geld("293.40"), geld("24.45"), geld("293.40")));
		assertThat(drittel.berechnet().eigenerAnteil())
				.isEqualTo(new VertragAntwort.VertragEigenerAnteil(geld("195.40"), geld("16.28"), geld("195.40")));
		assertThat(drittel.betrag()).isEqualTo(geld("586.80"));
	}

	@Test
	void ohneAnteilUnter100KeinEigenerAnteil() {
		var ohne = HaushaltKontext.fuer(haushalt, () -> service.anlegen(monatlichImJahr("10.00")));
		var ganz = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitAnteil(monatlichImJahr("10.00"), "100")));

		assertThat(ohne.anteilProzent()).isNull();
		assertThat(ohne.berechnet().eigenerAnteil()).isNull();
		assertThat(ganz.anteilProzent()).isEqualTo(new BigDecimal("100.0"));
		assertThat(ganz.berechnet().eigenerAnteil()).isNull();
		assertThat(HaushaltKontext.fuer(haushalt, ansicht::uebersicht).hatAnteile()).isFalse();
	}

	@Test
	void anteilAendernUndGleichenAnteilBehaeltVersion() {
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitAnteil(anfrage(versicherung), "50")));

		// 50 und 50.0 sind derselbe Anteil.
		var gleich = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(),
				aenderung(0, mitAnteil(anfrage(versicherung), "50.0"))));
		var geaendert = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(),
				aenderung(0, mitAnteil(anfrage(versicherung), "33.3"))));
		var entfernt = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(),
				aenderung(1, anfrage(versicherung))));

		assertThat(gleich.version()).isZero();
		assertThat(geaendert.version()).isEqualTo(1);
		assertThat(geaendert.anteilProzent()).isEqualTo(new BigDecimal("33.3"));
		assertThat(entfernt.anteilProzent()).isNull();
		assertThat(entfernt.berechnet().eigenerAnteil()).isNull();
	}

	/**
	 * Die Übersicht wendet den Anteil je Vertrag ungerundet an und rundet erst die Summe (ADR 0011). Zweimal jährlich
	 * 10,01 € zu 50 %: im Jahr 5,005 + 5,005 = 10,01 € (einzeln gerundet 10,02 €), im Monat 10,01 ÷ 12 = 0,83 €
	 * (einzeln gerundet 0,42 + 0,42 = 0,84 €). Dazu ein Vertrag ohne Anteil, der voll zählt.
	 */
	@Test
	void uebersichtZaehltNurDenAnteilUndRundetDieSumme() {
		int jahr = LocalDate.now(clock).getYear();
		var geteilt = mitAnteil(mit(anfrage(versicherung), preis(LocalDate.of(jahr, 1, 1), "10.01"),
				Zahlweise.JAEHRLICH, LocalDate.of(jahr, 1, 1),
				null), "50");
		HaushaltKontext.fuer(haushalt, () -> {
			var erster = service.anlegen(geteilt);
			service.anlegen(geteilt);
			assertThat(erster.berechnet().eigenerAnteil())
					.isEqualTo(new VertragAntwort.VertragEigenerAnteil(geld("5.01"), geld("0.42"), geld("5.01")));
			return null;
		});

		var nurGeteilte = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);
		HaushaltKontext.fuer(haushalt, () -> service.anlegen(monatlichImJahr("12.00")));
		var mitVollem = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);

		assertThat(nurGeteilte.kostenImJahr()).isEqualTo(euro("10.01"));
		assertThat(nurGeteilte.kostenProMonat()).isEqualTo(euro("0.83"));
		assertThat(nurGeteilte.hatAnteile()).isTrue();
		// 10,01 + 144,00 im Jahr; im Monat 154,01 ÷ 12 = 12,834 → 12,83.
		assertThat(mitVollem.kostenImJahr()).isEqualTo(euro("154.01"));
		assertThat(mitVollem.kostenProMonat()).isEqualTo(euro("12.83"));
	}

	/** Ein beendeter geteilter Vertrag, der im Jahr nichts mehr gekostet hat, zählt nicht und setzt kein Kennzeichen. */
	@Test
	void uebersichtOhneAnteilVonVorjahrBeendetem() {
		LocalDate januar = LocalDate.of(LocalDate.now(clock).getYear(), 1, 1);
		HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitAnteil(mit(anfrage(versicherung),
				preis(januar.minusMonths(1), "10.00"), Zahlweise.MONATLICH, januar.minusMonths(1), januar.minusDays(1)), "50")));

		var uebersicht = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);

		assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("0.00"));
		assertThat(uebersicht.hatAnteile()).isFalse();
	}

	/** {@code a} mit den Einmalkosten {@code eintraege}. */
	private static VertragAnfrage mitEinmalkosten(VertragAnfrage a, VertragEinmalkostenAnfrage... eintraege) {
		return new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(), a.preise(),
				a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), List.of(eintraege), a.preissteigerung(),
				a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(),
				a.beginn(), a.laufzeitende(), a.verlaengerung(), a.kuendigungsfristMonate(), a.gekuendigtZum(), a.notiz());
	}

	private static VertragEinmalkostenAnfrage einmal(String bezeichnung, String wert, LocalDate faelligAm) {
		return new VertragEinmalkostenAnfrage(bezeichnung, wert, iso(faelligAm));
	}

	/** Sortiert nach Fälligkeit und Bezeichnung, gleiche Einträge bleiben; die Summe zählt alle, voll. */
	@Test
	void einmalkostenSortiertUndSummiert() {
		int jahr = LocalDate.now(clock).getYear();
		var router = einmal("Router", "99.99", LocalDate.of(jahr, 3, 1));
		var anschluss = einmal("Anschluss", "49.00", LocalDate.of(jahr - 1, 3, 1));
		var anfrage = mitEinmalkosten(mitAnteil(monatlichImJahr("10.00"), "50"), router, anschluss, router);

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage));

		assertThat(vertrag.einmalkosten()).containsExactly(
				new VertragEinmalkostenAntwort("Anschluss", geld("49.00"), LocalDate.of(jahr - 1, 3, 1)),
				new VertragEinmalkostenAntwort("Router", geld("99.99"), LocalDate.of(jahr, 3, 1)),
				new VertragEinmalkostenAntwort("Router", geld("99.99"), LocalDate.of(jahr, 3, 1)));
		assertThat(vertrag.berechnet().einmalkosten()).isEqualTo(geld("248.98"));
		// Laufende Kosten und eigener Anteil ohne Einmalkosten.
		assertThat(vertrag.berechnet().kostenImJahr()).isEqualTo(geld("120.00"));
		assertThat(vertrag.berechnet().eigenerAnteil())
				.isEqualTo(new VertragAntwort.VertragEigenerAnteil(geld("5.00"), geld("5.00"), geld("60.00")));
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(vertrag.id()))).isEqualTo(vertrag);
	}

	@Test
	void ohneEinmalkostenSummeNullInDerWaehrungDerPreise() {
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));

		assertThat(vertrag.einmalkosten()).isEmpty();
		assertThat(vertrag.berechnet().einmalkosten()).isEqualTo(geld("0.00"));
	}

	/** Andere Reihenfolge ist keine Änderung; Entfernen schon, und der Vertrag lässt sich mit Einträgen löschen. */
	@Test
	void einmalkostenAendernUndLoeschen() {
		LocalDate heute = LocalDate.now(clock);
		var a = einmal("Router", "99.99", heute);
		var b = einmal("Anschluss", "49.00", heute.minusDays(1));
		var angelegt = HaushaltKontext.fuer(haushalt,
				() -> service.anlegen(mitEinmalkosten(anfrage(versicherung), a, b)));

		var gleich = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(),
				aenderung(0, mitEinmalkosten(anfrage(versicherung), b, a))));
		var weniger = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(),
				aenderung(0, mitEinmalkosten(anfrage(versicherung), a))));

		assertThat(gleich.version()).isZero();
		assertThat(weniger.version()).isEqualTo(1);
		assertThat(weniger.einmalkosten()).extracting(VertragEinmalkostenAntwort::bezeichnung).containsExactly("Router");
		assertThat(weniger.berechnet().einmalkosten()).isEqualTo(geld("99.99"));
		HaushaltKontext.fuer(haushalt, () -> {
			service.loeschen(angelegt.id(), 1);
			return null;
		});
		assertThat(jdbc.sql("SELECT count(*) FROM vertrag_einmalkosten WHERE vertrag_id = ?").param(angelegt.id())
				.query(Long.class).single()).isZero();
	}

	/**
	 * Einmalkosten im Jahr über alle Verträge, je mit dem Anteil ungerundet, erst die Summe gerundet (ADR 0011):
	 * zweimal 10,01 € zu 50 % sind 10,01 € (einzeln gerundet 10,02 €). Einträge im Vorjahr zählen nicht.
	 */
	@Test
	void uebersichtEinmalkostenImJahrMitAnteil() {
		int jahr = LocalDate.now(clock).getYear();
		var geteilt = mitEinmalkosten(mitAnteil(monatlichImJahr("10.00"), "50"),
				einmal("Router", "10.01", LocalDate.of(jahr, 3, 1)), einmal("Alt", "99.00", LocalDate.of(jahr - 1, 3, 1)));
		HaushaltKontext.fuer(haushalt, () -> {
			service.anlegen(geteilt);
			service.anlegen(geteilt);
			return null;
		});

		var uebersicht = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);

		assertThat(uebersicht.einmalkostenImJahr()).isEqualTo(euro("10.01"));
		// Laufende Kosten ohne Einmalkosten: zweimal 120 € zur Hälfte.
		assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("120.00"));
	}

	/** Ein im Vorjahr beendeter geteilter Vertrag zählt mit seinen Einmalkosten im Jahr und setzt {@code hatAnteile}. */
	@Test
	void uebersichtEinmalkostenAuchVonBeendeten() {
		LocalDate januar = LocalDate.of(LocalDate.now(clock).getYear(), 1, 1);
		HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitEinmalkosten(mitAnteil(mit(anfrage(versicherung),
								preis(januar.minusMonths(1), "10.00"), Zahlweise.MONATLICH, januar.minusMonths(1), januar.minusDays(1)),
						"33.3"),
				einmal("Rücksendung Router", "30.00", januar.plusDays(10)))));

		var uebersicht = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);

		assertThat(uebersicht.laufendeVertraege()).isZero();
		assertThat(uebersicht.kostenImJahr()).isEqualTo(euro("0.00"));
		assertThat(uebersicht.einmalkostenImJahr()).isEqualTo(euro("9.99"));
		assertThat(uebersicht.hatAnteile()).isTrue();
	}

	/** {@code a} mit Preissteigerung, Garantie und Erinnerung. */
	private static VertragAnfrage mitSteigerung(VertragAnfrage a, VertragPreissteigerungAnfrage steigerung,
			LocalDate garantieBis, boolean erinnerung) {
		return new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(), a.preise(),
				a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(), steigerung,
				iso(garantieBis), erinnerung, a.kuendbar(), a.beginn(), a.laufzeitende(), a.verlaengerung(),
				a.kuendigungsfristMonate(), a.gekuendigtZum(), a.notiz());
	}

	/** Monatlich 10 € seit einem Jahr, jedes Quartal 1 € teurer ab heute: Die Erhöhung heute ist schon fällig. */
	private VertragAnfrage steigtAbHeute() {
		LocalDate heute = LocalDate.now(clock);
		LocalDate beginn = heute.minusYears(1);
		return mitSteigerung(mit(anfrage(versicherung), preis(beginn, "10.00"), Zahlweise.MONATLICH, beginn, null),
				new VertragPreissteigerungAnfrage(Steigerungsart.BETRAG, null, "1.00",
						Erhoehungsrhythmus.VIERTELJAEHRLICH, iso(heute)), null, true);
	}

	/** Ein Termin heute ist fällig: Das Speichern legt ihn als automatischen Preis an, die Prognose beginnt danach. */
	@Test
	void rechnetMitDerPrognose() {
		LocalDate heute = LocalDate.now(clock);

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(steigtAbHeute()));

		assertThat(vertrag.preissteigerung()).isEqualTo(new VertragPreissteigerungAntwort(Steigerungsart.BETRAG, null,
				geld("1.00"), Erhoehungsrhythmus.VIERTELJAEHRLICH, heute));
		assertThat(vertrag.preise()).containsExactly(
				new VertragPreisAntwort(heute.minusYears(1), geld("10.00"), Preiszeilenart.FRUEHER, false),
				new VertragPreisAntwort(heute, geld("11.00"), Preiszeilenart.AKTUELL, true));
		assertThat(vertrag.betrag()).isEqualTo(geld("11.00"));
		assertThat(vertrag.betragErrechnet()).isFalse();
		assertThat(vertrag.berechnet().kostenProMonat()).isEqualTo(geld("11.00"));
		// Termine wie in der Prognose: Ist heute ein Monatsletzter, bleiben sie es (30.11. → 28.02. → 31.05.).
		assertThat(vertrag.berechnet().prognose()).containsExactly(
				new Prognosepreis(Monate.plus(heute, 3), geld("12.00")),
				new Prognosepreis(Monate.plus(heute, 6), geld("13.00")),
				new Prognosepreis(Monate.plus(heute, 9), geld("14.00")));
		assertThat(vertrag.berechnet().naechstePreisaenderung())
				.isEqualTo(new Preisaenderung(Monate.plus(heute, 3), geld("12.00"), Preisaenderungsart.PROGNOSE));
		// Prognose im Jahr nur, wenn die nächste Erhöhung noch in dieses Jahr fällt.
		boolean prognoseImJahr = Monate.plus(heute, 3).getYear() == heute.getYear();
		assertThat(vertrag.berechnet().kostenImJahrMitPrognose()).isEqualTo(prognoseImJahr);
		assertThat(vertrag.berechnet().preisverlauf()).extracting(Preispunkt::art).containsExactly(Preispunktart.GEZAHLT,
				Preispunktart.GEZAHLT, Preispunktart.PROGNOSE, Preispunktart.PROGNOSE, Preispunktart.PROGNOSE);
		assertThat(HaushaltKontext.fuer(haushalt, ansicht::uebersicht).kostenImJahrMitPrognose())
				.isEqualTo(prognoseImJahr);
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(vertrag.id()))).isEqualTo(vertrag);
	}

	/** Seit fünf Jahren und zehn Tagen, jährlich +2&nbsp;% ab einem Jahr nach Beginn: fünf fällige Stufen (#159). */
	private VertragAnfrage seitFuenfJahren() {
		LocalDate beginn = LocalDate.now(clock).minusYears(5).minusDays(10);
		return mitSteigerung(mit(anfrage(versicherung), preis(beginn, "100.00"), Zahlweise.MONATLICH, beginn, null),
				new VertragPreissteigerungAnfrage(Steigerungsart.PROZENT, "2", null,
						Erhoehungsrhythmus.JAEHRLICH, iso(beginn.plusYears(1))), null, true);
	}

	private static List<VertragPreisAnfrage> zurueck(List<VertragPreisAntwort> preise) {
		return preise.stream()
				.map(p -> new VertragPreisAnfrage(iso(p.gueltigAb()), p.betrag().toPlainString(), p.automatisch())).toList();
	}

	/** {@code a} in der Währung {@code waehrung}. */
	private static VertragAnfrage inWaehrung(VertragAnfrage a, String waehrung) {
		return new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), waehrung,
				a.preise(), a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(), a.preissteigerung(),
				a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(), a.beginn(), a.laufzeitende(),
				a.verlaengerung(), a.kuendigungsfristMonate(), a.gekuendigtZum(), a.notiz());
	}

	/**
	 * In ISK rundet jede Stufe auf ganze Kronen, die nächste rechnet mit der gerundeten weiter: 100 → 102 → 104,04 →
	 * 104 → 106,08 → 106 → 108,12 → 108 → 110,16 → 110; die Prognose 110 × 1,02 = 112,2 → 112.
	 */
	@Test
	void stufenInDerWaehrungOhneNachkommastellen() {
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(inWaehrung(seitFuenfJahren(), "ISK")));

		assertThat(vertrag.preise()).extracting(p -> p.betrag().toPlainString())
				.containsExactly("100", "102", "104", "106", "108", "110");
		assertThat(vertrag.berechnet().prognose()).first().extracting(Prognosepreis::betrag)
				.isEqualTo(new BigDecimal("112"));
	}

	/**
	 * Wechselt ein Vertrag mit automatischen Stufen die Währung, passen sich alle Beträge an ihre Nachkommastellen an;
	 * die Stufen bleiben automatisch und werden nicht neu berechnet (ADR 0033).
	 */
	@Test
	void waehrungswechselPasstAutomatischeStufenAn() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));

		var inIsk = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(), aenderung(0,
				inWaehrung(mit(a, zurueck(vertrag.preise()), a.zahlweise(), a.beginnAlsDatum(), null), "ISK"))));

		assertThat(inIsk.waehrung()).isEqualTo(Waehrung.ISK);
		assertThat(inIsk.preise()).extracting(p -> p.betrag().toPlainString(), VertragPreisAntwort::automatisch)
				.containsExactly(tuple("100", false), tuple("102", true), tuple("104", true),
						tuple("106", true), tuple("108", true), tuple("110", true));
	}

	@Test
	void legtVergangeneErhoehungenAlsAutomatischePreiseAn() {
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(seitFuenfJahren()));
		LocalDate beginn = vertrag.beginn();

		assertThat(vertrag.preise()).extracting(VertragPreisAntwort::gueltigAb, p -> p.betrag().toPlainString(),
				VertragPreisAntwort::automatisch).containsExactly(
				tuple(beginn, "100.00", false), tuple(beginn.plusYears(1), "102.00", true),
				tuple(beginn.plusYears(2), "104.04", true), tuple(beginn.plusYears(3), "106.12", true),
				tuple(beginn.plusYears(4), "108.24", true), tuple(beginn.plusYears(5), "110.40", true));
		assertThat(vertrag.betrag()).isEqualTo(geld("110.40"));
		assertThat(vertrag.betragErrechnet()).isFalse();
		assertThat(vertrag.berechnet().prognose()).first()
				.isEqualTo(new Prognosepreis(beginn.plusYears(6), geld("112.61")));
		assertThat(jdbc.sql("SELECT count(*) FROM vertrag_preis WHERE vertrag_id = ? AND automatisch")
				.param(vertrag.id()).query(Long.class).single()).isEqualTo(5);
	}

	/** Unverändert zurückgeschickt bleibt alles, wie es ist, auch die Version. */
	@Test
	void aendernBehaeltAutomatischePreise() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));

		var geaendert = HaushaltKontext.fuer(haushalt,
				() -> service.aendern(vertrag.id(), aenderung(0, mit(a, zurueck(vertrag.preise()), a.zahlweise(),
						a.beginnAlsDatum(), null))));

		assertThat(geaendert.preise()).isEqualTo(vertrag.preise());
		assertThat(geaendert.version()).isZero();
	}

	/** Ein geänderter automatischer Preis ist danach eingetragen; die späteren bleiben, wie sie sind. */
	@Test
	void geaenderterAutomatischerPreisIstEingetragen() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));
		var preise = new ArrayList<>(zurueck(vertrag.preise()));
		var dritter = preise.get(3);
		preise.set(3, new VertragPreisAnfrage(dritter.gueltigAb(), "107.00", true));

		var geaendert = HaushaltKontext.fuer(haushalt,
				() -> service.aendern(vertrag.id(), aenderung(0, mit(a, preise, a.zahlweise(), a.beginnAlsDatum(), null))));

		assertThat(geaendert.preise()).extracting(VertragPreisAntwort::automatisch)
				.containsExactly(false, true, true, false, true, true);
		assertThat(geaendert.preise().get(3).betrag()).isEqualTo(geld("107.00"));
		assertThat(geaendert.preise().get(5).betrag()).isEqualTo(geld("110.40"));
	}

	/** {@code automatisch} für einen Eintrag, den das Backend nicht angelegt hat, wird ein eingetragener Preis. */
	@Test
	void unbekannterAutomatischerPreisIstEingetragen() {
		LocalDate heute = LocalDate.now(clock);
		var preise = List.of(new VertragPreisAnfrage(iso(heute.minusYears(1)), "10.00", true));

		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mit(anfrage(versicherung), preise,
				Zahlweise.MONATLICH, heute.minusYears(1), null)));

		assertThat(vertrag.preise()).extracting(VertragPreisAntwort::automatisch).containsExactly(false);
	}

	/** Eine gelöschte Stufe in der Mitte bleibt eine Lücke; die übrigen bleiben, wie sie sind. */
	@Test
	void geloeschteStufeBleibtWeg() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));
		var ohneMitte = new ArrayList<>(zurueck(vertrag.preise()));
		ohneMitte.remove(2);

		var luecke = HaushaltKontext.fuer(haushalt,
				() -> service.aendern(vertrag.id(), aenderung(0, mit(a, ohneMitte, a.zahlweise(), a.beginnAlsDatum(), null))));

		assertThat(luecke.preise()).extracting(VertragPreisAntwort::gueltigAb).doesNotContain(vertrag.preise().get(2).gueltigAb())
				.hasSize(5);
		assertThat(luecke.betrag()).isEqualTo(geld("110.40"));
	}

	/** Eine geänderte Regel wirkt nur nach vorn: Gespeicherte Stufen bleiben, die Prognose rechnet mit der neuen. */
	@Test
	void geaenderteRegelWirktNurNachVorn() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));
		var steigerung = a.preissteigerung();
		var dreiProzent = mitSteigerung(mit(a, zurueck(vertrag.preise()), a.zahlweise(), a.beginnAlsDatum(), null),
				new VertragPreissteigerungAnfrage(Steigerungsart.PROZENT, "3", null,
						steigerung.rhythmus(), steigerung.naechsteAm()), null, true);

		var geaendert = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(), aenderung(0, dreiProzent)));

		assertThat(geaendert.preise()).isEqualTo(vertrag.preise());
		assertThat(geaendert.berechnet().prognose()).first()
				.isEqualTo(new Prognosepreis(vertrag.beginn().plusYears(6), geld("113.71")));
	}

	/** Bestehende Verträge ohne gespeicherte Stufen: errechnet beim Lesen, angelegt beim nächsten Speichern. */
	@Test
	void errechnetBisZumNaechstenSpeichern() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));
		jdbc.sql("DELETE FROM vertrag_preis WHERE vertrag_id = ? AND automatisch").param(vertrag.id()).update();
		jdbc.sql("UPDATE vertrag SET preissteigerung_betrachtet_bis = NULL WHERE id = ?").param(vertrag.id()).update();

		var gelesen = HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(vertrag.id()));

		assertThat(gelesen.betrag()).isEqualTo(geld("110.40"));
		assertThat(gelesen.betragErrechnet()).isTrue();
		assertThat(gelesen.preise()).singleElement().extracting(VertragPreisAntwort::art).isEqualTo(Preiszeilenart.AKTUELL);
		assertThat(gelesen.berechnet().preisverlauf()).extracting(Preispunkt::art).containsExactly(Preispunktart.GEZAHLT,
				Preispunktart.ERRECHNET, Preispunktart.ERRECHNET, Preispunktart.ERRECHNET, Preispunktart.ERRECHNET,
				Preispunktart.ERRECHNET, Preispunktart.PROGNOSE, Preispunktart.PROGNOSE, Preispunktart.PROGNOSE);
		assertThat(gelesen.berechnet().kostenImJahrMitPrognose()).isTrue();
		assertThat(gelesen.berechnet().preiszeilen())
				.extracting(Anzeigezeile::art, Anzeigezeile::errechnet)
				.containsExactly(tuple(Preiszeilenart.FRUEHER, false), tuple(Preiszeilenart.FRUEHER, true),
						tuple(Preiszeilenart.FRUEHER, true), tuple(Preiszeilenart.FRUEHER, true),
						tuple(Preiszeilenart.FRUEHER, true), tuple(Preiszeilenart.AKTUELL, true));

		var gespeichert = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(),
				aenderung(0, mit(a, zurueck(gelesen.preise()), a.zahlweise(), a.beginnAlsDatum(), null))));
		assertThat(gespeichert.preise()).isEqualTo(vertrag.preise());
		assertThat(gespeichert.betragErrechnet()).isFalse();
		assertThat(gespeichert.berechnet().preiszeilen()).noneMatch(Anzeigezeile::errechnet).last()
				.extracting(Anzeigezeile::art, Anzeigezeile::automatisch).containsExactly(Preiszeilenart.AKTUELL, true);
	}

	/** Speichern ohne die neueste bzw. ohne alle automatischen Stufen: Sie entstehen nicht neu (#162). */
	@Test
	void geloeschteStufenEntstehenNichtNeu() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));
		assertThat(vertrag.preissteigerungBetrachtetBis()).isEqualTo(LocalDate.now(clock));
		var ohneNeueste = new ArrayList<>(zurueck(vertrag.preise()));
		ohneNeueste.removeLast();

		var fallA = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(),
				aenderung(0, mit(a, ohneNeueste, a.zahlweise(), a.beginnAlsDatum(), null))));

		assertThat(fallA.preise()).hasSize(5);
		assertThat(fallA.betrag()).isEqualTo(geld("108.24"));
		assertThat(fallA.betragErrechnet()).isFalse();
		assertThat(fallA.berechnet().preisverlauf()).extracting(Preispunkt::art).doesNotContain(Preispunktart.ERRECHNET);
		assertThat(fallA.berechnet().prognose()).first()
				.isEqualTo(new Prognosepreis(vertrag.beginn().plusYears(6), geld("110.40")));

		var fallC = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(),
				aenderung(fallA.version(), mit(a, zurueck(fallA.preise()).subList(0, 1), a.zahlweise(), a.beginnAlsDatum(),
						null))));

		assertThat(fallC.preise()).singleElement().extracting(VertragPreisAntwort::automatisch).isEqualTo(false);
		assertThat(fallC.betrag()).isEqualTo(geld("100.00"));
		assertThat(fallC.betragErrechnet()).isFalse();
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(vertrag.id()))).isEqualTo(fallC);
	}

	/** Mit {@code preissteigerungBetrachtetBis} aus der Antwort zeigt die Vorschau gelöschte Stufen nicht als neu. */
	@Test
	void vorschauLegtGeloeschteStufenNichtNeuAn() {
		var a = seitFuenfJahren();
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(a));
		var ohneNeueste = mit(a, zurueck(vertrag.preise()).subList(0, 5), a.zahlweise(), a.beginnAlsDatum(), null);
		var anfrage = vorschau(ohneNeueste);
		var mitBetrachtet = new VertragVorschauAnfrage(null, anfrage.preise(), anfrage.zahlweise(), anfrage.anteilProzent(),
				anfrage.einmalkosten(), anfrage.preissteigerung(), anfrage.preisgarantieBis(),
				iso(vertrag.preissteigerungBetrachtetBis()), anfrage.kuendbar(), anfrage.beginn(), anfrage.laufzeitende(),
				anfrage.verlaengerung(), anfrage.kuendigungsfristMonate(), anfrage.gekuendigtZum(), null);

		var vorschau = HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(mitBetrachtet));
		var gespeichert = HaushaltKontext.fuer(haushalt,
				() -> service.aendern(vertrag.id(), aenderung(0, ohneNeueste)));

		assertThat(vorschau.preise()).noneMatch(VertragVorschauPreisAntwort::neu).hasSize(5);
		assertThat(vorschau.betrag()).isEqualTo(gespeichert.betrag());
		assertThat(vorschau.preise()).extracting(VertragVorschauPreisAntwort::gueltigAb)
				.isEqualTo(gespeichert.preise().stream().map(VertragPreisAntwort::gueltigAb).toList());
		// Ohne den Wert (wie bei einem neuen Vertrag) wäre die gelöschte Stufe neu.
		assertThat(HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(anfrage)).preise())
				.filteredOn(VertragVorschauPreisAntwort::neu).hasSize(1);
	}

	/**
	 * Ohne Regel gespeichert bleibt nichts betrachtet: Bekommt der Vertrag später eine Regel, entstehen alle Stufen
	 * seit Beginn. Aus- und wieder eingeschaltet entstehen gelöschte Stufen dagegen nicht neu.
	 */
	@Test
	void regelSpaeterEingeschaltetOderAusUndAn() {
		var a = seitFuenfJahren();
		var ohneRegel = mitSteigerung(a, null, null, true);
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(ohneRegel));
		assertThat(vertrag.preissteigerungBetrachtetBis()).isNull();

		var mitRegel = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(), aenderung(0, a)));
		assertThat(mitRegel.preise()).hasSize(6);

		var aus = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(),
				aenderung(mitRegel.version(), mit(ohneRegel, zurueck(mitRegel.preise()).subList(0, 1), a.zahlweise(),
						a.beginnAlsDatum(), null))));
		var wiederAn = HaushaltKontext.fuer(haushalt, () -> service.aendern(vertrag.id(),
				aenderung(aus.version(), mit(a, zurueck(aus.preise()), a.zahlweise(), a.beginnAlsDatum(), null))));

		assertThat(aus.preissteigerungBetrachtetBis()).isEqualTo(LocalDate.now(clock));
		assertThat(wiederAn.preise()).hasSize(1);
	}

	/** Die Vorschau zeigt die Stufen, die das Speichern anlegt, und schlägt den Termin vor. */
	@Test
	void vorschauMitNeuenStufenUndVorschlag() {
		var a = seitFuenfJahren();

		var vorschau = HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(vorschau(a)));

		assertThat(vorschau.betrag()).isEqualTo(geld("110.40"));
		assertThat(vorschau.preise()).extracting(VertragVorschauPreisAntwort::neu)
				.containsExactly(false, true, true, true, true, true);
		assertThat(vorschau.preise()).filteredOn(VertragVorschauPreisAntwort::neu)
				.allMatch(VertragVorschauPreisAntwort::automatisch);
		assertThat(vorschau.vorschlagNaechsteAm()).isEqualTo(a.beginnAlsDatum().plusYears(1));
		var monatsende = new VertragVorschauAnfrage(null, null, null, null, null, new VertragVorschauPreissteigerung(null,
				null, null, Erhoehungsrhythmus.VIERTELJAEHRLICH, null), null, null, true, "2027-01-31", null,
				null, null, null, null);
		assertThat(HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(monatsende)).vorschlagNaechsteAm())
				.isEqualTo(LocalDate.of(2027, 4, 30));
		var ohneRhythmus = new VertragVorschauAnfrage(null, null, null, null, null, new VertragVorschauPreissteigerung(null,
				null, null, null, null), null, null, true, "2027-01-31", null, null, null, null, null);
		assertThat(HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(ohneRhythmus)).vorschlagNaechsteAm())
				.isNull();
	}

	@Test
	void ohneRegelKeinePrognose() {
		var vertrag = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));

		assertThat(vertrag.preissteigerung()).isNull();
		assertThat(vertrag.erinnerungSonderkuendigung()).isTrue();
		assertThat(vertrag.berechnet().prognose()).isEmpty();
		assertThat(vertrag.berechnet().kostenImJahrMitPrognose()).isFalse();
		assertThat(HaushaltKontext.fuer(haushalt, ansicht::uebersicht).kostenImJahrMitPrognose()).isFalse();
	}

	/** Gleiche Regel (2.5 wie 2.50) behält die Version; Garantie und Erinnerung werden gespeichert. */
	@Test
	void regelAendernUndEntfernen() {
		LocalDate heute = LocalDate.now(clock);
		var regel = new VertragPreissteigerungAnfrage(Steigerungsart.PROZENT, "2.5", null,
				Erhoehungsrhythmus.JAEHRLICH, iso(heute.plusMonths(2)));
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(mitSteigerung(anfrage(versicherung), regel,
				heute.plusMonths(1), false)));

		var gleich = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(), aenderung(0,
				mitSteigerung(anfrage(versicherung), new VertragPreissteigerungAnfrage(Steigerungsart.PROZENT,
								"2.50", null, Erhoehungsrhythmus.JAEHRLICH, iso(heute.plusMonths(2))),
						heute.plusMonths(1), false))));
		var ohne = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(), aenderung(0,
				anfrage(versicherung))));

		assertThat(angelegt.preissteigerung().prozent()).isEqualTo(new BigDecimal("2.50"));
		assertThat(angelegt.preisgarantieBis()).isEqualTo(heute.plusMonths(1));
		assertThat(angelegt.erinnerungSonderkuendigung()).isFalse();
		assertThat(gleich.version()).isZero();
		assertThat(ohne.version()).isEqualTo(1);
		assertThat(ohne.preissteigerung()).isNull();
		assertThat(ohne.preisgarantieBis()).isNull();
		assertThat(ohne.erinnerungSonderkuendigung()).isTrue();
	}

	@Test
	void uebersichtNenntDieNaechstenKuendigungsfristen() {
		LocalDate heute = LocalDate.now(clock);
		HaushaltKontext.fuer(haushalt, () -> {
			for (int i = 7; i >= 1; i--) {
				anlegen("Anbieter " + i, null, Zahlweise.JAEHRLICH, true, heute.plusDays(40 + 30L * i),
						Verlaengerung.ZWOELF_MONATE, 1, null);
			}
			// Endet ohne Kündigung oder ist jederzeit kündbar: keine Frist für die Kachel.
			anlegen("Mobilfunk GmbH", null, Zahlweise.MONATLICH, true, heute.plusDays(5), Verlaengerung.KEINE, null,
					null);
			anlegen("Streamingdienst", null, Zahlweise.MONATLICH, true, null, Verlaengerung.ZAHLUNGSINTERVALL, 0, null);
			return null;
		});

		var uebersicht = HaushaltKontext.fuer(haushalt, ansicht::uebersicht);
		var liste = HaushaltKontext.fuer(haushalt, ansicht::auflisten);

		assertThat(uebersicht.laufendeVertraege()).isEqualTo(9);
		assertThat(uebersicht.naechsteKuendigungsfristen())
				.extracting(VertragsuebersichtAntwort.AnstehendeKuendigung::anbieter)
				.containsExactly("Anbieter 1", "Anbieter 2", "Anbieter 3", "Anbieter 4");
		var erster = liste.stream().filter(v -> v.anbieter().equals("Anbieter 1")).findFirst().orElseThrow();
		assertThat(uebersicht.naechsteKuendigungsfristen().getFirst()).isEqualTo(
				new VertragsuebersichtAntwort.AnstehendeKuendigung(erster.id(), "Anbieter 1", null, euro("10.00"),
						Zahlweise.JAEHRLICH, erster.berechnet().kuendigung().kuendigenBis(), heute.plusDays(70),
						erster.berechnet().kuendigung().dringend()));
	}

	@Test
	void uebersichtOhneVertraegeNull() {
		assertThat(HaushaltKontext.fuer(haushalt, ansicht::uebersicht))
				.isEqualTo(new VertragsuebersichtAntwort(0, euro("0.00"), euro("0.00"), false, euro("0.00"), false, false,
						null, LocalDate.now(clock).getYear(), false, false, List.of()));
	}

	/** Die Werte von {@code a}, die die Vorschau braucht. */
	private static VertragVorschauAnfrage vorschau(VertragAnfrage a) {
		var steigerung = a.preissteigerung();
		return new VertragVorschauAnfrage(a.waehrung(),
				a.preise().stream().map(p -> new VertragVorschauPreis(p.gueltigAb(), p.betrag(), null)).toList(),
				a.zahlweise(), a.anteilProzent(),
				a.einmalkosten().stream()
						.map(e -> new VertragVorschauEinmalkosten(e.bezeichnung(), e.betrag(), e.faelligAm())).toList(),
				steigerung == null ? null : new VertragVorschauPreissteigerung(steigerung.art(), steigerung.prozent(),
						steigerung.betrag(), steigerung.rhythmus(), steigerung.naechsteAm()),
				a.preisgarantieBis(), null, a.kuendbar(), a.beginn(), a.laufzeitende(), a.verlaengerung(),
				a.kuendigungsfristMonate(), a.gekuendigtZum(), null);
	}

	/**
	 * Was die Vorschau für den gespeicherten Vertrag {@code v} zeigen muss, angelegt ohne automatische Preise: Die
	 * automatischen hat das Speichern angelegt, in der Vorschau sind sie {@code neu}.
	 */
	private static VertragVorschauAntwort wieGespeichert(VertragAntwort v) {
		var berechnet = v.berechnet();
		var steigerung = v.preissteigerung();
		return new VertragVorschauAntwort(v.betrag(), v.preise().stream()
				.map(p -> new VertragVorschauPreisAntwort(p.gueltigAb(), p.betrag(), p.art(), p.automatisch(),
						p.automatisch()))
				.toList(), berechnet.kostenProMonat(),
				berechnet.eigenerAnteil() == null ? null
						: new VertragVorschauAntwort.VertragVorschauEigenerAnteil(berechnet.eigenerAnteil().betrag(),
						berechnet.eigenerAnteil().kostenProMonat()),
				berechnet.naechstePreisaenderung(), berechnet.prognose(),
				v.einmalkosten().isEmpty() ? null : berechnet.einmalkosten(), berechnet.kuendigung(),
				steigerung == null ? null : steigerung.rhythmus().nach(v.beginn()));
	}

	/** Dieselbe Berechnung: Für vollständige Angaben zeigt die Vorschau, was der gespeicherte Vertrag berechnet. */
	@Test
	void vorschauWieGespeicherterVertrag() {
		var a = anfrage(versicherung);
		LocalDate heute = LocalDate.now(clock);
		var gekuendigt = new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(),
				a.preise(), a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(),
				a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), true, a.beginn(),
				a.laufzeitende(), a.verlaengerung(), a.kuendigungsfristMonate(), iso(heute.plusDays(30)), a.notiz());
		// Nicht kündbar mit Verlängerung und Frist: beides wird verworfen, auch die Frist in der Kündigung.
		var nichtKuendbar = new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(),
				a.preise(), a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(),
				a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), false, a.beginn(),
				a.laufzeitende(), a.verlaengerung(), 3, null, a.notiz());
		// Alles zusammen: mehrere Preise, Anteil, Einmalkosten, Preissteigerung mit Garantie.
		var preise = List.of(new VertragPreisAnfrage(iso(heute.minusMonths(5)), "10.00", null),
				new VertragPreisAnfrage(iso(heute.plusDays(40)), "11.00", null));
		var voll = mitSteigerung(mitEinmalkosten(mitAnteil(mit(anfrage(versicherung), preise, Zahlweise.MONATLICH,
						heute.minusMonths(5), null), "33.3"), einmal("Router", "99.99", heute)),
				new VertragPreissteigerungAnfrage(Steigerungsart.PROZENT, "2.5", null,
						Erhoehungsrhythmus.JAEHRLICH, iso(heute.plusMonths(2))), heute.plusMonths(3), true);

		for (var anfrage : List.of(a, gekuendigt, nichtKuendbar, voll, steigtAbHeute())) {
			var gespeichert = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage));

			assertThat(HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(vorschau(anfrage))))
					.isEqualTo(wieGespeichert(gespeichert));
		}
		assertThat(HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(vorschau(nichtKuendbar))).kuendigung()
				.fristMonate()).isNull();
		assertThat(HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(vorschau(voll))).prognose()).hasSize(3);
		assertThat(HaushaltKontext.fuer(haushalt, () -> vorschauService.vorschau(vorschau(voll))).eigenerAnteil())
				.isNotNull();
	}

	/** Die Angaben von {@code anfrage} als Änderung mit {@code version}. */
	static VertragAenderung aenderung(long version, VertragAnfrage a) {
		return new VertragAenderung(version, a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(),
				a.preise(), a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(), a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(), a.beginn(), a.laufzeitende(),
				a.verlaengerung(), a.kuendigungsfristMonate(), a.gekuendigtZum(), a.notiz(), List.of());
	}

	/** Wie {@link #anfrage}, aber monatlich 50 € statt jährlich 586,80 €. */
	private VertragAnfrage monatlich() {
		var a = anfrage(versicherung);
		return new VertragAnfrage(a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(),
				preis(a.beginnAlsDatum(), "50.00"),
				Zahlweise.MONATLICH, a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(), a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(), a.beginn(), a.laufzeitende(),
				a.verlaengerung(), a.kuendigungsfristMonate(), a.gekuendigtZum(), a.notiz());
	}

	@Test
	void aendertVertragUndLiefertNeueVersion() {
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));

		var geaendert = HaushaltKontext.fuer(haushalt,
				() -> service.aendern(angelegt.id(), aenderung(angelegt.version(), monatlich())));

		assertThat(geaendert.version()).isEqualTo(angelegt.version() + 1);
		assertThat(geaendert.zahlweise()).isEqualTo(Zahlweise.MONATLICH);
		// Zwölf Abbuchungen im Jahr am 1. (Beginn 01.01.2023).
		assertThat(geaendert.berechnet().kostenImJahr()).isEqualTo(geld("600.00"));
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(angelegt.id()))).isEqualTo(geaendert);
	}

	@Test
	void veralteteVersionKonflikt() {
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));
		HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(), aenderung(0, monatlich())));

		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt,
				() -> service.aendern(angelegt.id(), aenderung(0, anfrage(versicherung)))))
				.isInstanceOf(KonfliktException.class);
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(angelegt.id())).zahlweise())
				.isEqualTo(Zahlweise.MONATLICH);
	}

	@Test
	void aenderungOhneUnterschiedBehaeltVersion() {
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));

		var geaendert = HaushaltKontext.fuer(haushalt,
				() -> service.aendern(angelegt.id(), aenderung(0, anfrage(versicherung))));

		assertThat(geaendert.version()).isZero();
	}

	@Test
	void nichtKuendbarLeertVerlaengerungUndFrist() {
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));
		var a = anfrage(versicherung);
		var nichtKuendbar = new VertragAenderung(0L, a.anbieter(), a.bezeichnung(), a.kategorieId(), a.vertragsnummer(), a.waehrung(),
				a.preise(), a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(), a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), false, a.beginn(), a.laufzeitende(),
				a.verlaengerung(), a.kuendigungsfristMonate(), null, null, List.of());

		var geaendert = HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(), nichtKuendbar));

		assertThat(geaendert.verlaengerung()).isNull();
		assertThat(geaendert.kuendigungsfristMonate()).isNull();
		assertThat(geaendert.laufzeitende()).isEqualTo(a.laufzeitende());
		assertThat(geaendert.berechnet().kuendigung().art()).isEqualTo(Kuendigungsart.NICHT_KUENDBAR);
	}

	@Test
	void vertragEinesAnderenHaushaltsNichtGefunden() {
		UUID anderer = UUID.randomUUID();
		var fremder = HaushaltKontext.fuer(anderer, () -> service.anlegen(anfrage(versicherungIn(anderer))));

		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt,
				() -> service.aendern(fremder.id(), aenderung(0, anfrage(versicherung)))))
				.isInstanceOf(NichtGefundenException.class);
	}

	@Test
	void loeschtVertrag() {
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));

		HaushaltKontext.fuer(haushalt, () -> {
			service.loeschen(angelegt.id(), angelegt.version());
			return null;
		});

		assertThat(HaushaltKontext.fuer(haushalt, ansicht::auflisten)).isEmpty();
		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> {
			service.loeschen(angelegt.id(), angelegt.version());
			return null;
		})).isInstanceOf(NichtGefundenException.class);
	}

	@Test
	void loeschenMitVeralteterVersionKonflikt() {
		var angelegt = HaushaltKontext.fuer(haushalt, () -> service.anlegen(anfrage(versicherung)));
		HaushaltKontext.fuer(haushalt, () -> service.aendern(angelegt.id(), aenderung(0, monatlich())));

		assertThatThrownBy(() -> HaushaltKontext.fuer(haushalt, () -> {
			service.loeschen(angelegt.id(), 0);
			return null;
		})).isInstanceOf(KonfliktException.class);
		assertThat(HaushaltKontext.fuer(haushalt, () -> ansicht.abrufen(angelegt.id())).version()).isEqualTo(1);
	}

	private void anlegen(String anbieter, String bezeichnung, Zahlweise zahlweise, boolean kuendbar,
			LocalDate laufzeitende, Verlaengerung verlaengerung, Integer frist, LocalDate gekuendigtZum) {
		// Beginn vor einem Jahr im Raster von heute + 10 Tagen: ohne Laufzeitende enden die Verträge heute + 9 Tage.
		LocalDate beginn = LocalDate.now(clock).plusDays(10).minusYears(1);
		service.anlegen(new VertragAnfrage(anbieter, bezeichnung, versicherung, null, "EUR", preis(beginn, "10.00"), zahlweise,
				null, null, List.of(), null, null, true,
				kuendbar, iso(beginn), iso(laufzeitende), verlaengerung, frist,
				iso(gekuendigtZum), null));
	}

	/** Eigene Kategorien kommen erst mit #34; bis dahin direkt in die Tabelle. */
	private UUID kategorie(UUID haushaltId) {
		return TestKategorien.eigene(jdbc, haushaltId, "Eigene");
	}

}
