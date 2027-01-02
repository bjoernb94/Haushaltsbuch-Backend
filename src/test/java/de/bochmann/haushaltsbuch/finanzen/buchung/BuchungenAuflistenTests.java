package de.bochmann.haushaltsbuch.finanzen.buchung;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Buchungen eines Kontos monatsweise lesen, durchsuchen und nach Kategorie filtern (KO-2 bis KO-5, KO-12, AN-15). */
@IntegrationTest
class BuchungenAuflistenTests {

	private static final AtomicLong KONTONUMMERN = new AtomicLong(1_000);

	/** Wie das {@code Clock}-Bean, das in Tests die echte Zeit hat. */
	private static final LocalDate HEUTE = LocalDate.now(ZoneId.of("Europe/Berlin"));

	private static final YearMonth DIESER_MONAT = YearMonth.from(HEUTE);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	private TestHaushalt haushalt;

	@BeforeEach
	void haushalt() {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
	}

	// --- Hilfen ---

	private String konto(TestHaushalt als) throws Exception {
		String body = """
				{"bankSchluessel": "ING", "bankName": null, "name": "Haushaltskonto", "kontotyp": "GIROKONTO",
				 "waehrung": "EUR", "iban": "%s", "zinssatz": null}
				""".formatted(Testibans.deutsch(Testibans.ING, KONTONUMMERN.getAndIncrement()));
		String antwort = mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf()).with(als.anmeldung())
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(antwort, "$.id");
	}

	private String konto() throws Exception {
		return konto(haushalt);
	}

	/** Eine Buchung von Hand; {@code kontostandDavor} nur bei der ersten. */
	private String vonHand(String kontoId, String richtung, String betrag, LocalDate datum, String name,
			String verwendungszweck, String kontostandDavor) throws Exception {
		return vonHand(haushalt, kontoId, richtung, betrag, datum, name, verwendungszweck, kontostandDavor);
	}

	private String vonHand(TestHaushalt als, String kontoId, String richtung, String betrag, LocalDate datum,
			String name, String verwendungszweck, String kontostandDavor) throws Exception {
		String body = """
				{"richtung": "%s", "betrag": "%s", "datum": "%s", "name": "%s", "verwendungszweck": %s,
				 "kontostandDavor": %s}
				""".formatted(richtung, betrag, datum, name,
				verwendungszweck == null ? "null" : "\"" + verwendungszweck + "\"",
				kontostandDavor == null ? "null" : "\"" + kontostandDavor + "\"");
		String antwort = mockMvc.perform(post("/api/finanzen/bankkonten/{id}/buchungen", kontoId).with(csrf())
						.with(als.anmeldung()).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(antwort, "$.id");
	}

	/** Wie der Import (#325) sie anlegen wird: aus einem Kontoauszug, mit dem Namen laut Bank. */
	private String importiert(String kontoId, String betrag, LocalDate datum, String nameLautBank,
			String verwendungszweck) {
		UUID id = UUID.randomUUID();
		// Zeitpunkt aus der JVM wie bei den Buchungen über die API, nicht now() der Datenbank: Deren Uhr kann um
		// Millisekunden abweichen, und die Reihenfolge am selben Tag hängt an angelegt_am.
		Timestamp jetzt = Timestamp.from(Instant.now());
		jdbc.sql("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name_laut_bank, verwendungszweck,
				    herkunft, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, ?, ?, ?, 'IMPORT', 0, ?, ?)""")
				.params(id, haushalt.haushaltId(), UUID.fromString(kontoId), datum, new BigDecimal(betrag),
						nameLautBank, verwendungszweck, jetzt, jetzt)
				.update();
		return id.toString();
	}

	/** Ein übernommener Kontoauszug über einen Monat mit Anfangs- und Endsaldo, wie ihn die Übernahme speichert. */
	private void auszug(String kontoId, YearMonth monat, String anfangssaldo, String endsaldo) {
		UUID importId = UUID.randomUUID();
		UUID dateiId = UUID.randomUUID();
		UUID auszugId = UUID.randomUUID();
		Timestamp jetzt = Timestamp.from(Instant.now());
		jdbc.sql("""
				INSERT INTO kontoimport (id, haushalt_id, bankkonto_id, zustand, fehlversuche, letzte_aenderung_am,
				    version, angelegt_am, geaendert_am, uebernommen_am)
				VALUES (?, ?, ?, 'UEBERNOMMEN', 0, ?, 0, ?, ?, ?)""")
				.params(importId, haushalt.haushaltId(), UUID.fromString(kontoId), jetzt, jetzt, jetzt, jetzt)
				.update();
		jdbc.sql("""
				INSERT INTO kontoimport_datei (id, haushalt_id, kontoimport_id, name, groesse, pruefsumme, format,
				    ergebnis, leseversuche, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, 'Auszug.csv', 1, ?, 'CSV', 'GELESEN', 1, 0, ?, ?)""")
				.params(dateiId, haushalt.haushaltId(), importId, "0".repeat(64), jetzt, jetzt)
				.update();
		jdbc.sql("""
				INSERT INTO kontoauszug (id, haushalt_id, kontoimport_datei_id, von, bis, version, angelegt_am,
				    geaendert_am)
				VALUES (?, ?, ?, ?, ?, 0, ?, ?)""")
				.params(auszugId, haushalt.haushaltId(), dateiId, monat.atDay(1), monat.atEndOfMonth(), jetzt, jetzt)
				.update();
		saldo(kontoId, auszugId, "ANFANGSSALDO", monat.atDay(1).minusDays(1), anfangssaldo, jetzt);
		saldo(kontoId, auszugId, "ENDSALDO", monat.atEndOfMonth(), endsaldo, jetzt);
	}

	private void saldo(String kontoId, UUID auszugId, String art, LocalDate datum, String betrag, Timestamp jetzt) {
		jdbc.sql("""
				INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, datum, betrag, quelle, version,
				    angelegt_am, geaendert_am, kontoauszug_id, art)
				VALUES (?, ?, ?, ?, ?, 'AUSZUG', 0, ?, ?, ?, ?)""")
				.params(UUID.randomUUID(), haushalt.haushaltId(), UUID.fromString(kontoId), datum,
						new BigDecimal(betrag), jetzt, jetzt, auszugId, art)
				.update();
	}

	/** {@code anzahl} importierte Buchungen über je −1,00 im Monat. */
	private void importiert(String kontoId, YearMonth monat, int anzahl) {
		for (int i = 0; i < anzahl; i++) {
			importiert(kontoId, "-1", monat.atDay(1 + i % monat.lengthOfMonth()), "Bäckerei", null);
		}
	}

	private ResultActions auflisten(TestHaushalt als, String kontoId, String... parameter) throws Exception {
		MockHttpServletRequestBuilder anfrage = get("/api/finanzen/bankkonten/{id}/buchungen", kontoId)
				.with(als.anmeldung());
		for (int i = 0; i < parameter.length; i += 2) {
			anfrage.param(parameter[i], parameter[i + 1]);
		}
		return mockMvc.perform(anfrage);
	}

	private ResultActions auflisten(String kontoId, String... parameter) throws Exception {
		return auflisten(haushalt, kontoId, parameter).andExpect(status().isOk());
	}

	/** Die Namen aller Buchungen der Antwort in ihrer Reihenfolge, Anfangsbestand als {@code null}. */
	private List<String> namen(ResultActions antwort) throws Exception {
		return JsonPath.read(antwort.andReturn().getResponse().getContentAsString(), "$.monate[*].buchungen[*].name");
	}

	// --- Liste ---

	/** Ohne Buchungen gibt es keinen Monat, auch keinen angefragten; den laufenden nennt die Antwort trotzdem. */
	@Test
	void ohneBuchungenLeer() throws Exception {
		String kontoId = konto();
		for (String[] parameter : new String[][] {{}, {"monat", "2024-08"}, {"suche", "Kino"}}) {
			auflisten(kontoId, parameter)
					.andExpect(jsonPath("$.waehrung").value("EUR"))
					.andExpect(jsonPath("$.monate", hasSize(0)))
					.andExpect(jsonPath("$.ersterMonat").isEmpty())
					.andExpect(jsonPath("$.letzterMonat").isEmpty())
					.andExpect(jsonPath("$.laufenderMonat").value(DIESER_MONAT.toString()))
					.andExpect(jsonPath("$.monateMitBuchungen", hasSize(0)))
					.andExpect(jsonPath("$.weitereTreffer").value(false));
		}
	}

	/**
	 * KO-2 bis KO-4: nach Monaten, neueste zuerst, mit Summe ab zwei Buchungen; der Anfangsbestand ist gekennzeichnet,
	 * nicht änderbar und zählt nicht in der Summe.
	 */
	@Test
	void nachMonatenMitSummeUndAnfangsbestand() throws Exception {
		String kontoId = konto();
		YearMonth vorvorigerMonat = DIESER_MONAT.minusMonths(2);
		YearMonth vorigerMonat = DIESER_MONAT.minusMonths(1);
		LocalDate erster = vorvorigerMonat.atDay(10);
		String id = vonHand(kontoId, "AUSGABE", "42", erster, "Konzertkarten", "Reihe 3", "1250");
		vonHand(kontoId, "EINNAHME", "100.5", vorigerMonat.atDay(3), "Erstattung", null, null);
		vonHand(kontoId, "AUSGABE", "20", vorigerMonat.atDay(20), "Tanken", null, null);

		auflisten(kontoId, "monat", vorigerMonat.toString())
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].monat").value(vorigerMonat.toString()))
				.andExpect(jsonPath("$.monate[0].summe").value("80.50"))
				.andExpect(jsonPath("$.monate[0].einnahmen").value("100.50"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("20.00"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].name").value("Tanken"))
				.andExpect(jsonPath("$.monate[0].buchungen[1].name").value("Erstattung"))
				.andExpect(jsonPath("$.monate[0].buchungen[1].richtung").value("EINNAHME"))
				.andExpect(jsonPath("$.monate[0].buchungen[1].betragMitVorzeichen").value("100.50"));
		// Eine Buchung und der Anfangsbestand: keine Summe, und der Anfangsbestand ist keine Einnahme.
		ResultActions antwort = auflisten(kontoId, "monat", vorvorigerMonat.toString())
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].monat").value(vorvorigerMonat.toString()))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty())
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("42.00"))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(2)))
				.andExpect(jsonPath("$.monate[0].buchungen[0].id").value(id))
				.andExpect(jsonPath("$.monate[0].buchungen[0].version").value(0))
				.andExpect(jsonPath("$.monate[0].buchungen[0].herkunft").value("VON_HAND"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].kennzeichen").value("VON_HAND_ERFASST"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].richtung").value("AUSGABE"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].betrag").value("42.00"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].betragMitVorzeichen").value("-42.00"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].datum").value(erster.toString()))
				.andExpect(jsonPath("$.monate[0].buchungen[0].name").value("Konzertkarten"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].nameLautBank").isEmpty())
				.andExpect(jsonPath("$.monate[0].buchungen[0].verwendungszweck").value("Reihe 3"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].nameAenderbar").value(true))
				.andExpect(jsonPath("$.monate[0].buchungen[0].angabenAenderbar").value(true))
				.andExpect(jsonPath("$.monate[0].buchungen[0].loeschbar").value(true))
				.andExpect(jsonPath("$.monate[0].buchungen[0].berechnung").isEmpty());
		String anfangsbestand = "$.monate[0].buchungen[1].";
		antwort.andExpect(jsonPath(anfangsbestand + "id").isEmpty())
				.andExpect(jsonPath(anfangsbestand + "version").isEmpty())
				.andExpect(jsonPath(anfangsbestand + "herkunft").value("ANFANGSBESTAND"))
				.andExpect(jsonPath(anfangsbestand + "kennzeichen").value("AUTOMATISCH_BERECHNET"))
				.andExpect(jsonPath(anfangsbestand + "richtung").isEmpty())
				.andExpect(jsonPath(anfangsbestand + "betrag").value("1250.00"))
				.andExpect(jsonPath(anfangsbestand + "betragMitVorzeichen").value("1250.00"))
				.andExpect(jsonPath(anfangsbestand + "datum").value(erster.minusDays(1).toString()))
				.andExpect(jsonPath(anfangsbestand + "name").isEmpty())
				.andExpect(jsonPath(anfangsbestand + "nameAenderbar").value(false))
				.andExpect(jsonPath(anfangsbestand + "angabenAenderbar").value(false))
				.andExpect(jsonPath(anfangsbestand + "loeschbar").value(false))
				.andExpect(jsonPath(anfangsbestand + "berechnung.grund").value("EINGEGEBENER_KONTOSTAND"))
				.andExpect(jsonPath(anfangsbestand + "berechnung.fehltVon").isEmpty())
				.andExpect(jsonPath(anfangsbestand + "berechnung.fehltBis").isEmpty())
				.andExpect(jsonPath(anfangsbestand + "berechnung.saldoDavor").isEmpty())
				.andExpect(jsonPath(anfangsbestand + "berechnung.saldoDanach").value("1250.00"))
				.andExpect(jsonPath(anfangsbestand + "berechnung.datei").isEmpty());
	}

	/** Liegt die erste Buchung am Monatsersten, steht der Anfangsbestand allein im Vormonat. */
	@Test
	void anfangsbestandAllein() throws Exception {
		String kontoId = konto();
		YearMonth monat = DIESER_MONAT.minusMonths(1);
		vonHand(kontoId, "AUSGABE", "42", monat.atDay(1), "Konzertkarten", null, "-82.80");

		auflisten(kontoId, "monat", monat.minusMonths(1).toString())
				.andExpect(jsonPath("$.ersterMonat").value(monat.minusMonths(1).toString()))
				.andExpect(jsonPath("$.monateMitBuchungen", contains(monat.toString(), monat.minusMonths(1).toString())))
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].monat").value(monat.minusMonths(1).toString()))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty())
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("0.00"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].herkunft").value("ANFANGSBESTAND"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].betrag").value("82.80"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].betragMitVorzeichen").value("-82.80"));
	}

	/** BU-4, BU-5: Aus einem Auszug ist nur der Name änderbar, ohne Kennzeichen; ohne Saldo kein Anfangsbestand. */
	@Test
	void importierteBuchung() throws Exception {
		String kontoId = konto();
		String id = importiert(kontoId, "-12.5", HEUTE, "REWE SAGT DANKE", "Karte 1234");

		auflisten(kontoId)
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].buchungen[0].id").value(id))
				.andExpect(jsonPath("$.monate[0].buchungen[0].herkunft").value("IMPORT"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].kennzeichen").isEmpty())
				.andExpect(jsonPath("$.monate[0].buchungen[0].name").value("REWE SAGT DANKE"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].nameLautBank").value("REWE SAGT DANKE"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].nameAenderbar").value(true))
				.andExpect(jsonPath("$.monate[0].buchungen[0].angabenAenderbar").value(false))
				.andExpect(jsonPath("$.monate[0].buchungen[0].loeschbar").value(false));
	}

	/** Bei gleichem Tag kommt die zuletzt angelegte zuerst. */
	@Test
	void gleicherTagZuletztAngelegteZuerst() throws Exception {
		String kontoId = konto();
		LocalDate tag = DIESER_MONAT.minusMonths(1).atDay(15);
		vonHand(kontoId, "AUSGABE", "1", tag, "Erste", null, "0");
		vonHand(kontoId, "AUSGABE", "2", tag, "Zweite", null, null);
		vonHand(kontoId, "AUSGABE", "3", tag, "Dritte", null, null);

		assertNamen(auflisten(kontoId, "monat", YearMonth.from(tag).toString()), "Dritte", "Zweite", "Erste", null);
	}

	// --- Monate ---

	/**
	 * KO-2, KO-12: Ohne Angabe kommt der laufende Monat, auch ohne Buchungen; jeder Monat vom ersten bis zum laufenden
	 * kommt als genau ein Eintrag mit allen seinen Buchungen. Außerhalb kommt die Grenze.
	 */
	@Test
	void monatsweise() throws Exception {
		String kontoId = konto();
		YearMonth neuester = DIESER_MONAT.minusMonths(1);
		importiert(kontoId, neuester, 60);
		importiert(kontoId, neuester.minusMonths(2), 1);
		importiert(kontoId, neuester.minusMonths(5), 5);
		List<String> mitBuchungen = List.of(neuester.toString(), neuester.minusMonths(2).toString(),
				neuester.minusMonths(5).toString());

		auflisten(kontoId)
				.andExpect(jsonPath("$.ersterMonat").value(neuester.minusMonths(5).toString()))
				.andExpect(jsonPath("$.letzterMonat").value(DIESER_MONAT.toString()))
				.andExpect(jsonPath("$.laufenderMonat").value(DIESER_MONAT.toString()))
				.andExpect(jsonPath("$.monateMitBuchungen", is(mitBuchungen)))
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].monat").value(DIESER_MONAT.toString()))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(0)))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty())
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("0.00"))
				.andExpect(jsonPath("$.weitereTreffer").value(false));
		auflisten(kontoId, "monat", neuester.toString())
				.andExpect(jsonPath("$.monate[*].monat", contains(neuester.toString())))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(60)))
				.andExpect(jsonPath("$.monate[0].summe").value("-60.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("60.00"))
				.andExpect(jsonPath("$.monateMitBuchungen", is(mitBuchungen)));
		// Ein Monat ohne Buchungen dazwischen lässt sich wählen.
		auflisten(kontoId, "monat", neuester.minusMonths(1).toString())
				.andExpect(jsonPath("$.monate[*].monat", contains(neuester.minusMonths(1).toString())))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(0)));
		auflisten(kontoId, "monat", neuester.minusMonths(9).toString())
				.andExpect(jsonPath("$.monate[*].monat", contains(neuester.minusMonths(5).toString())))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(5)));
		auflisten(kontoId, "monat", DIESER_MONAT.plusMonths(3).toString())
				.andExpect(jsonPath("$.monate[*].monat", contains(DIESER_MONAT.toString())));
	}

	/** Eine Buchung nach heute (aus einem Auszug) verschiebt den letzten Monat; ohne Angabe bleibt es der laufende. */
	@Test
	void buchungNachHeute() throws Exception {
		String kontoId = konto();
		importiert(kontoId, "-1", DIESER_MONAT.minusMonths(1).atDay(3), "Bäckerei", null);
		importiert(kontoId, "-2", DIESER_MONAT.plusMonths(2).atDay(3), "Vorgemerkt", null);

		auflisten(kontoId)
				.andExpect(jsonPath("$.monate[*].monat", contains(DIESER_MONAT.toString())))
				.andExpect(jsonPath("$.ersterMonat").value(DIESER_MONAT.minusMonths(1).toString()))
				.andExpect(jsonPath("$.letzterMonat").value(DIESER_MONAT.plusMonths(2).toString()))
				.andExpect(jsonPath("$.monateMitBuchungen", contains(DIESER_MONAT.plusMonths(2).toString(),
						DIESER_MONAT.minusMonths(1).toString())));
		assertNamen(auflisten(kontoId, "monat", DIESER_MONAT.plusMonths(5).toString()), "Vorgemerkt");
	}

	/**
	 * KS-5, KO-12: Ein Ausgleich steht in seinem Monat, gekennzeichnet und nicht änderbar; ein Monat mit nur ihm hat
	 * einen Eintrag, aber weder Einnahmen noch Ausgaben. Gefunden wird er über den Betrag, nicht über Text.
	 */
	@Test
	void ausgleichInSeinemMonat() throws Exception {
		String kontoId = konto();
		YearMonth erster = DIESER_MONAT.minusMonths(5);
		YearMonth luecke = erster.plusMonths(1);
		YearMonth dritter = erster.plusMonths(2);
		auszug(kontoId, erster, "100", "90");
		importiert(kontoId, "-10", erster.atDay(5), "Bäckerei", null);
		auszug(kontoId, dritter, "50", "45");
		importiert(kontoId, "-5", dritter.atDay(5), "Kiosk", null);

		auflisten(kontoId, "monat", luecke.toString())
				.andExpect(jsonPath("$.ersterMonat").value(erster.minusMonths(1).toString()))
				.andExpect(jsonPath("$.monateMitBuchungen", contains(dritter.toString(), luecke.toString(),
						erster.toString(), erster.minusMonths(1).toString())))
				.andExpect(jsonPath("$.monate[*].monat", contains(luecke.toString())))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty())
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("0.00"))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].buchungen[0].id").isEmpty())
				.andExpect(jsonPath("$.monate[0].buchungen[0].herkunft").value("AUSGLEICH"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].kennzeichen").value("AUTOMATISCH_BERECHNET"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].richtung").isEmpty())
				.andExpect(jsonPath("$.monate[0].buchungen[0].betrag").value("40.00"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].betragMitVorzeichen").value("-40.00"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].datum").value(luecke.atEndOfMonth().toString()))
				.andExpect(jsonPath("$.monate[0].buchungen[0].loeschbar").value(false))
				.andExpect(jsonPath("$.monate[0].buchungen[0].berechnung.saldoDavor").value("90.00"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].berechnung.saldoDanach").value("50.00"));
		assertThat(herkuenfte(auflisten(kontoId, "betrag", "40"))).containsExactly("AUSGLEICH");
		assertNamen(auflisten(kontoId, "suche", "Ausgleich"));
	}

	// --- Suche ---

	/** KO-5, BU-5: Text irgendwo in Name, Name laut Bank oder Verwendungszweck, Groß- und Kleinschreibung egal. */
	@Test
	void suchtText() throws Exception {
		String kontoId = konto();
		LocalDate tag = DIESER_MONAT.minusMonths(1).atDay(5);
		vonHand(kontoId, "AUSGABE", "10", tag, "Stromabschlag", null, "0");
		vonHand(kontoId, "AUSGABE", "11", tag, "Miete", "Abschlag Strom Dezember", null);
		String id = importiert(kontoId, "-12", tag, "STADTWERKE STROM", null);
		vonHand(kontoId, "AUSGABE", "13", tag, "Bäckerei", null, null);
		aendernName(kontoId, id, YearMonth.from(tag), "Licht");

		assertNamen(auflisten(kontoId, "suche", "strom"), "Licht", "Miete", "Stromabschlag");
		assertNamen(auflisten(kontoId, "suche", "BÄCK"), "Bäckerei");
		assertNamen(auflisten(kontoId, "suche", "Kino"));
	}

	/** {@code %} und {@code _} sind im Suchtext gewöhnliche Zeichen. */
	@Test
	void suchtextOhnePlatzhalter() throws Exception {
		String kontoId = konto();
		vonHand(kontoId, "AUSGABE", "10", HEUTE, "10% Rabatt", null, "0");
		vonHand(kontoId, "AUSGABE", "11", HEUTE, "Gutschein", null, null);

		assertNamen(auflisten(kontoId, "suche", "%"), "10% Rabatt");
		assertNamen(auflisten(kontoId, "suche", "_"));
	}

	/** Der Betrag gilt als Anfang, ohne Vorzeichen: {@code 42} findet 42,00, 42,50 und 420,00, aber nicht 4,20. */
	@Test
	void suchtBetragAlsAnfang() throws Exception {
		String kontoId = konto();
		LocalDate tag = DIESER_MONAT.minusMonths(1).atDay(5);
		vonHand(kontoId, "AUSGABE", "42", tag, "Zweiundvierzig", null, "1000");
		vonHand(kontoId, "EINNAHME", "42.5", tag, "Einnahme", null, null);
		vonHand(kontoId, "AUSGABE", "420", tag, "Vierhundertzwanzig", null, null);
		vonHand(kontoId, "AUSGABE", "425", tag, "Vierhundertfünfundzwanzig", null, null);
		vonHand(kontoId, "AUSGABE", "4.2", tag, "Vier", null, null);

		assertNamenInBeliebigerReihenfolge(auflisten(kontoId, "betrag", "42"), "Zweiundvierzig", "Einnahme",
				"Vierhundertzwanzig", "Vierhundertfünfundzwanzig");
		assertNamenInBeliebigerReihenfolge(auflisten(kontoId, "betrag", "42."), "Zweiundvierzig", "Einnahme");
		assertNamenInBeliebigerReihenfolge(auflisten(kontoId, "betrag", "42.5"), "Einnahme");
		assertNamenInBeliebigerReihenfolge(auflisten(kontoId, "betrag", "42.00"), "Zweiundvierzig");
		// Der Anfangsbestand über 1000,00 findet sich über den Betrag, aber nicht über den Text.
		assertNamen(auflisten(kontoId, "betrag", "100"), (String) null);
		assertNamen(auflisten(kontoId, "suche", "Anfangsbestand"));
	}

	/** Das Datum gilt als Anfang: ein Tag, ein Monat, mehrere Monate oder ein Jahr. */
	@Test
	void suchtDatumAlsAnfang() throws Exception {
		String kontoId = konto();
		importiert(kontoId, "-1", LocalDate.of(2025, 10, 5), "Oktober", null);
		importiert(kontoId, "-1", LocalDate.of(2025, 12, 18), "Dezember", null);
		importiert(kontoId, "-1", LocalDate.of(2025, 12, 1), "Erster", null);
		importiert(kontoId, "-1", LocalDate.of(2025, 2, 18), "Februar", null);
		importiert(kontoId, "-1", LocalDate.of(2024, 12, 18), "Vorjahr", null);

		assertNamen(auflisten(kontoId, "datum", "2025-12-18"), "Dezember");
		assertNamen(auflisten(kontoId, "datum", "2025-12"), "Dezember", "Erster");
		assertNamen(auflisten(kontoId, "datum", "2025-1"), "Dezember", "Erster", "Oktober");
		assertNamen(auflisten(kontoId, "datum", "2025"), "Dezember", "Erster", "Oktober", "Februar");
		assertNamen(auflisten(kontoId, "datum", "2025-12-1"), "Dezember");
	}

	/**
	 * Ein Treffer in einer Angabe genügt; die Summen gelten nur für die Treffer, und alle kommen auf einmal, auch über
	 * mehr als eine Seite.
	 */
	@Test
	void sucheLiefertAlleTrefferMitIhrenSummen() throws Exception {
		String kontoId = konto();
		YearMonth neuester = DIESER_MONAT.minusMonths(1);
		importiert(kontoId, neuester, 60);
		importiert(kontoId, "-42", neuester.minusMonths(3).atDay(2), "Kino", null);
		importiert(kontoId, "-7", neuester.minusMonths(3).atDay(3), "Kiosk", null);
		importiert(kontoId, "-8", neuester.minusMonths(3).atDay(4), "Zeitung", null);
		importiert(kontoId, "-9", neuester.minusMonths(5).atDay(4), "Theater", "42 Plätze");

		List<String> mitBuchungen = List.of(neuester.toString(), neuester.minusMonths(3).toString(),
				neuester.minusMonths(5).toString());
		auflisten(kontoId, "suche", "42", "betrag", "42", "monat", neuester.minusMonths(5).toString())
				.andExpect(jsonPath("$.ersterMonat").value(neuester.minusMonths(5).toString()))
				.andExpect(jsonPath("$.letzterMonat").value(DIESER_MONAT.toString()))
				.andExpect(jsonPath("$.monateMitBuchungen", is(mitBuchungen)))
				.andExpect(jsonPath("$.monate[*].monat", contains(neuester.minusMonths(3).toString(),
						neuester.minusMonths(5).toString())))
				.andExpect(jsonPath("$.monate[0].buchungen[0].name").value("Kino"))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty())
				.andExpect(jsonPath("$.monate[1].buchungen[0].name").value("Theater"));
		auflisten(kontoId, "suche", "Ki")
				.andExpect(jsonPath("$.monate[0].summe").value("-49.00"))
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("49.00"));
		auflisten(kontoId, "suche", "Bäckerei")
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(60)))
				.andExpect(jsonPath("$.monate[0].summe").value("-60.00"));
		// Leere Angaben suchen nicht: Es kommt der Monat.
		auflisten(kontoId, "suche", " ", "betrag", "", "monat", neuester.toString())
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(60)));
	}

	/**
	 * Eine Suche liefert höchstens die neuesten 200 gespeicherten Buchungen; der Anfangsbestand zählt nicht mit und fehlt,
	 * sobald es mehr Treffer gibt.
	 */
	@Test
	void sucheHoechstens200Treffer() throws Exception {
		String kontoId = konto();
		YearMonth aeltester = DIESER_MONAT.minusMonths(3);
		vonHand(kontoId, "AUSGABE", "1", aeltester.atDay(1), "Erste", null, "100");
		importiert(kontoId, aeltester.plusMonths(1), 199);

		ResultActions genau200 = auflisten(kontoId, "betrag", "1")
				.andExpect(jsonPath("$.monate[*].buchungen[*]", hasSize(201)))
				.andExpect(jsonPath("$.weitereTreffer").value(false));
		assertThat(herkuenfte(genau200)).endsWith("VON_HAND", "ANFANGSBESTAND");

		importiert(kontoId, aeltester.plusMonths(2), 1);
		ResultActions mehrAls200 = auflisten(kontoId, "betrag", "1")
				.andExpect(jsonPath("$.monate[*].buchungen[*]", hasSize(200)))
				.andExpect(jsonPath("$.monate[*].monat", contains(aeltester.plusMonths(2).toString(),
						aeltester.plusMonths(1).toString())))
				.andExpect(jsonPath("$.weitereTreffer").value(true))
				.andExpect(jsonPath("$.ersterMonat").value(aeltester.minusMonths(1).toString()));
		assertThat(herkuenfte(mehrAls200)).containsOnly("IMPORT");
	}

	/** Die SPA übersetzt die Eingabe; was nicht passt, ist eine ungültige Anfrage. */
	@Test
	void ungueltigeAngaben() throws Exception {
		String kontoId = konto();

		for (String[] parameter : new String[][] {{"betrag", "-42"}, {"betrag", "1.234,50"}, {"betrag", "42.505"},
				{"datum", "18.12.2026"}, {"datum", "2026-123"}, {"monat", "2026-13"}, {"monat", "12.2026"}}) {
			auflisten(haushalt, kontoId, parameter)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
		}
	}

	// --- Filter nach Kategorie ---

	/**
	 * AN-15: Der Filter grenzt den Monat ein, ohne Anfangsbestand. Liste, Summe und die Monate mit Buchungen zeigen nur
	 * Treffer; Einnahmen, Ausgaben und die Grenzen der Monatswahl bleiben wie ohne Filter.
	 */
	@Test
	void filterGrenztDenMonatEin() throws Exception {
		String kontoId = konto();
		UUID lebensmittel = kategorie(KategorieSchluessel.LEBENSMITTEL);
		YearMonth voriger = DIESER_MONAT.minusMonths(1);
		YearMonth vorvoriger = DIESER_MONAT.minusMonths(2);
		zuordnen(vonHand(kontoId, "AUSGABE", "30", vorvoriger.atDay(5), "Markt", null, "100"), lebensmittel);
		zuordnen(vonHand(kontoId, "AUSGABE", "12.5", voriger.atDay(3), "Bäcker", null, null), lebensmittel);
		zuordnen(vonHand(kontoId, "AUSGABE", "7.5", voriger.atDay(9), "Rewe", null, null), lebensmittel);
		vonHand(kontoId, "EINNAHME", "500", voriger.atDay(1), "Gehalt", null, null);
		vonHand(kontoId, "AUSGABE", "9", DIESER_MONAT.atDay(1), "Kino", null, null);

		ResultActions antwort = auflisten(kontoId, "kategorie", lebensmittel.toString(), "monat", voriger.toString())
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].monat").value(voriger.toString()))
				.andExpect(jsonPath("$.monate[0].summe").value("-20.00"))
				.andExpect(jsonPath("$.monate[0].einnahmen").value("500.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("20.00"))
				.andExpect(jsonPath("$.ersterMonat").value(vorvoriger.toString()))
				.andExpect(jsonPath("$.letzterMonat").value(DIESER_MONAT.toString()))
				.andExpect(jsonPath("$.monateMitBuchungen", contains(voriger.toString(), vorvoriger.toString())))
				.andExpect(jsonPath("$.weitereTreffer").value(false));
		assertNamen(antwort, "Rewe", "Bäcker");
		// Der Anfangsbestand steht im Monat, kommt im Filter aber nie vor.
		auflisten(kontoId, "kategorie", lebensmittel.toString(), "monat", vorvoriger.toString())
				.andExpect(jsonPath("$.monate[0].buchungen[*].herkunft", contains("VON_HAND")))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty());
		auflisten(kontoId, "kategorie", Kategoriefilter.OHNE, "monat", voriger.toString())
				.andExpect(jsonPath("$.monate[0].buchungen[*].name", contains("Gehalt")))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty())
				.andExpect(jsonPath("$.monateMitBuchungen", contains(DIESER_MONAT.toString(), voriger.toString())));
		// Ein Monat ohne Treffer ist kein Fehler; der Filter ändert den Zeitraum nicht.
		auflisten(kontoId, "kategorie", lebensmittel.toString())
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].monat").value(DIESER_MONAT.toString()))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(0)))
				.andExpect(jsonPath("$.monate[0].summe").isEmpty())
				.andExpect(jsonPath("$.monate[0].ausgaben").value("9.00"));
		// Leer zählt nicht: Es kommt der Monat wie ohne Filter.
		assertNamen(auflisten(kontoId, "kategorie", "", "monat", voriger.toString()), "Rewe", "Bäcker", "Gehalt");
	}

	/** Die Anzahl der offenen und die Kategorien gelten für das ganze Konto, unabhängig von Monat, Filter und Suche. */
	@Test
	void anzahlOhneKategorieUndKategorienImKonto() throws Exception {
		String kontoId = konto();
		UUID lebensmittel = kategorie(KategorieSchluessel.LEBENSMITTEL);
		UUID freizeit = kategorie(KategorieSchluessel.FREIZEIT);
		zuordnen(vonHand(kontoId, "AUSGABE", "30", DIESER_MONAT.minusMonths(3).atDay(5), "Markt", null, "100"),
				lebensmittel);
		zuordnen(vonHand(kontoId, "AUSGABE", "12", DIESER_MONAT.minusMonths(1).atDay(3), "Kino", null, null),
				freizeit);
		zuordnen(vonHand(kontoId, "AUSGABE", "8", DIESER_MONAT.minusMonths(1).atDay(4), "Rewe", null, null),
				lebensmittel);
		vonHand(kontoId, "AUSGABE", "5", DIESER_MONAT.minusMonths(2).atDay(1), "Offen", null, null);
		importiert(kontoId, "-3", DIESER_MONAT.minusMonths(1).atDay(7), "Kiosk", null);
		// Buchungen eines anderen Kontos zählen nicht.
		String anderes = konto();
		zuordnen(vonHand(anderes, "AUSGABE", "1", HEUTE, "Anderes", null, "0"), kategorie(KategorieSchluessel.GEHALT));
		vonHand(anderes, "AUSGABE", "1", HEUTE, "Auch offen", null, null);

		List<String> kategorien = Stream.of(lebensmittel, freizeit).sorted().map(UUID::toString)
				.toList();
		for (String[] parameter : new String[][] {{}, {"monat", DIESER_MONAT.minusMonths(3).toString()},
				{"kategorie", lebensmittel.toString()}, {"kategorie", Kategoriefilter.OHNE}, {"suche", "Kino"},
				{"kategorie", Kategoriefilter.OHNE, "alleMonate", "true"}}) {
			auflisten(kontoId, parameter)
					.andExpect(jsonPath("$.anzahlOhneKategorie").value(2))
					.andExpect(jsonPath("$.kategorienImKonto", is(kategorien)));
		}
	}

	/** Mit Suche müssen Kategorie und Suche zutreffen; dann gilt wie bei jeder Suche: alle Monate, Summen der Treffer. */
	@Test
	void filterMitSuche() throws Exception {
		String kontoId = konto();
		UUID freizeit = kategorie(KategorieSchluessel.FREIZEIT);
		YearMonth voriger = DIESER_MONAT.minusMonths(1);
		zuordnen(vonHand(kontoId, "AUSGABE", "42", voriger.minusMonths(2).atDay(2), "Kino", null, "42"), freizeit);
		zuordnen(vonHand(kontoId, "AUSGABE", "10", voriger.atDay(2), "Kino Snacks", null, null), freizeit);
		zuordnen(vonHand(kontoId, "AUSGABE", "30", voriger.atDay(3), "Theater", null, null), freizeit);
		vonHand(kontoId, "AUSGABE", "12", voriger.atDay(4), "Kino ohne", null, null);
		vonHand(kontoId, "EINNAHME", "100", voriger.atDay(5), "Gehalt", null, null);

		ResultActions antwort = auflisten(kontoId, "kategorie", freizeit.toString(), "suche", "kino", "monat",
				DIESER_MONAT.toString())
				.andExpect(jsonPath("$.monate[*].monat", contains(voriger.toString(),
						voriger.minusMonths(2).toString())))
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("10.00"))
				.andExpect(jsonPath("$.monateMitBuchungen", contains(voriger.toString(),
						voriger.minusMonths(2).toString())));
		assertNamen(antwort, "Kino Snacks", "Kino");
		// Der Anfangsbestand passt zum Betrag 42, kommt mit dem Filter aber nicht vor.
		assertNamen(auflisten(kontoId, "kategorie", freizeit.toString(), "betrag", "42"), "Kino");
		assertNamen(auflisten(kontoId, "kategorie", Kategoriefilter.OHNE, "suche", "kino"), "Kino ohne");
	}

	/** „Alle zuordnen“: die offenen aus allen Monaten, höchstens die neuesten 200; {@code monat} gilt nicht. */
	@Test
	void alleMonateLiefertDieOffenen() throws Exception {
		String kontoId = konto();
		UUID lebensmittel = kategorie(KategorieSchluessel.LEBENSMITTEL);
		YearMonth aeltester = DIESER_MONAT.minusMonths(4);
		vonHand(kontoId, "AUSGABE", "1", aeltester.atDay(1), "Erste", null, "100");
		zuordnen(vonHand(kontoId, "AUSGABE", "2", aeltester.plusMonths(1).atDay(1), "Zugeordnet", null, null),
				lebensmittel);
		vonHand(kontoId, "AUSGABE", "3", aeltester.plusMonths(2).atDay(1), "Offen", null, null);

		ResultActions antwort = auflisten(kontoId, "kategorie", Kategoriefilter.OHNE, "alleMonate", "true", "monat",
				aeltester.plusMonths(1).toString())
				.andExpect(jsonPath("$.monate[*].monat", contains(aeltester.plusMonths(2).toString(),
						aeltester.toString())))
				.andExpect(jsonPath("$.monateMitBuchungen", contains(aeltester.plusMonths(2).toString(),
						aeltester.toString())))
				.andExpect(jsonPath("$.weitereTreffer").value(false))
				.andExpect(jsonPath("$.anzahlOhneKategorie").value(2));
		assertNamen(antwort, "Offen", "Erste");

		importiert(kontoId, aeltester.plusMonths(3), 199);
		auflisten(kontoId, "kategorie", Kategoriefilter.OHNE, "alleMonate", "true")
				.andExpect(jsonPath("$.monate[*].buchungen[*]", hasSize(200)))
				.andExpect(jsonPath("$.monate[*].monat", contains(aeltester.plusMonths(3).toString(),
						aeltester.plusMonths(2).toString())))
				.andExpect(jsonPath("$.weitereTreffer").value(true))
				.andExpect(jsonPath("$.anzahlOhneKategorie").value(201));
	}

	/**
	 * Eine unbekannte, fremde oder gelöschte Kategorie findet nichts, ohne Fehler: Der Filter steht in der Adresse der
	 * SPA. Nach einer ausgeblendeten lässt sich weiter filtern.
	 */
	@Test
	void unbekannteKategorieLeerAusgeblendeteFilterbar() throws Exception {
		String kontoId = konto();
		UUID freizeit = kategorie(KategorieSchluessel.FREIZEIT);
		zuordnen(vonHand(kontoId, "AUSGABE", "12", HEUTE, "Kino", null, "100"), freizeit);
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		UUID fremde = TestKategorien.id(jdbc, fremder.haushaltId(), KategorieSchluessel.FREIZEIT);

		for (UUID id : new UUID[] {UUID.randomUUID(), fremde}) {
			auflisten(kontoId, "kategorie", id.toString())
					.andExpect(jsonPath("$.monate[0].buchungen", hasSize(0)))
					.andExpect(jsonPath("$.monateMitBuchungen", hasSize(0)));
			auflisten(kontoId, "kategorie", id.toString(), "suche", "Kino")
					.andExpect(jsonPath("$.monate", hasSize(0)));
		}
		jdbc.sql("UPDATE kategorie SET ausgeblendet = TRUE WHERE id = ?").param(freizeit).update();
		assertNamen(auflisten(kontoId, "kategorie", freizeit.toString()), "Kino");
	}

	/** Die SPA schickt nur {@code OHNE} oder eine ID, und „Alle Monate“ nur für die offenen, ohne Suche. */
	@Test
	void ungueltigerFilter() throws Exception {
		String kontoId = konto();
		String id = kategorie(KategorieSchluessel.FREIZEIT).toString();

		for (String[] parameter : new String[][] {{"kategorie", "ohne"}, {"kategorie", "Freizeit"},
				{"kategorie", id + "0"}, {"alleMonate", "true"}, {"alleMonate", "ja"},
				{"kategorie", id, "alleMonate", "true"},
				{"kategorie", Kategoriefilter.OHNE, "alleMonate", "true", "suche", "Kino"},
				{"kategorie", Kategoriefilter.OHNE, "alleMonate", "true", "datum", "2026"}}) {
			auflisten(haushalt, kontoId, parameter)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
		}
		auflisten(kontoId, "kategorie", id, "alleMonate", "false");
	}

	private UUID kategorie(KategorieSchluessel schluessel) {
		return TestKategorien.id(jdbc, haushalt.haushaltId(), schluessel);
	}

	/** Direkt in die Tabelle, wie es das Ändern der Buchung von Hand speichert. */
	private void zuordnen(String buchungId, UUID kategorieId) {
		jdbc.sql("UPDATE buchung SET kategorie_id = ?, kategorie_herkunft = 'VON_HAND' WHERE id = ?")
				.params(kategorieId, UUID.fromString(buchungId)).update();
	}

	// --- Zugriff ---

	/** Pflicht-Test zur Trennung der Haushalte: Die Buchungen eines anderen Haushalts sind „nicht gefunden“. */
	@Test
	void kontoEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String kontoId = konto();
		vonHand(kontoId, "AUSGABE", "1", HEUTE, "Kaffee", null, "0");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		auflisten(fremder, kontoId)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		auflisten(fremder, kontoId, "suche", "Kaffee").andExpect(status().isNotFound());
	}

	/**
	 * HR-1 bis HR-3: Ein privates Konto eines anderen Mitglieds gibt es nicht, ein sichtbares liest jeder. Ändern und
	 * löschen lässt sich darin nichts, auch keine Buchung von Hand.
	 */
	@Test
	void kontoEinesAnderenMitglieds() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		String kontoId = konto(anderes);
		vonHand(anderes, kontoId, "AUSGABE", "5.00", HEUTE, "Kino", null, "100.00");
		importiert(kontoId, "-1", HEUTE, "Kaffee", null);

		auflisten(haushalt, kontoId).andExpect(status().isNotFound());
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(kontoId))
				.update();
		auflisten(kontoId)
				.andExpect(jsonPath("$.monate[0].buchungen[?(@.herkunft != 'ANFANGSBESTAND')]", hasSize(2)))
				.andExpect(jsonPath("$.monate[*].buchungen[*].nameAenderbar", everyItem(is(false))))
				.andExpect(jsonPath("$.monate[*].buchungen[*].angabenAenderbar", everyItem(is(false))))
				.andExpect(jsonPath("$.monate[*].buchungen[*].loeschbar", everyItem(is(false))));
		// Der Inhaber darf wie immer nach der Herkunft.
		auflisten(anderes, kontoId)
				.andExpect(jsonPath("$.monate[0].buchungen[?(@.herkunft == 'VON_HAND')].loeschbar", contains(true)))
				.andExpect(jsonPath("$.monate[0].buchungen[?(@.herkunft == 'IMPORT')].nameAenderbar", contains(true)));
	}

	// --- Prüfungen ---

	/** BU-4: Bei einer Buchung aus einem Auszug ändert sich nur der Name, die übrigen Angaben bleiben. */
	private void aendernName(String kontoId, String id, YearMonth monat, String name) throws Exception {
		String antwort = auflisten(kontoId, "monat", monat.toString()).andReturn().getResponse().getContentAsString();
		Map<String, Object> buchung = JsonPath.<List<Map<String, Object>>>read(antwort,
				"$.monate[*].buchungen[?(@.id == '" + id + "')]").getFirst();
		String aenderung = """
				{"version": %s, "richtung": "%s", "betrag": "%s", "datum": "%s", "name": "%s", "verwendungszweck": null}
				""".formatted(buchung.get("version"), buchung.get("richtung"), buchung.get("betrag"),
				buchung.get("datum"), name);
		mockMvc.perform(put("/api/finanzen/bankkonten/{konto}/buchungen/{id}", kontoId, id).with(csrf())
						.with(haushalt.anmeldung()).contentType(MediaType.APPLICATION_JSON).content(aenderung))
				.andExpect(status().isOk());
	}

	private List<String> herkuenfte(ResultActions antwort) throws Exception {
		return JsonPath.read(antwort.andReturn().getResponse().getContentAsString(),
				"$.monate[*].buchungen[*].herkunft");
	}

	private void assertNamen(ResultActions antwort, String... erwartet) throws Exception {
		assertThat(namen(antwort)).containsExactly(erwartet);
	}

	private void assertNamenInBeliebigerReihenfolge(ResultActions antwort, String... erwartet) throws Exception {
		antwort.andExpect(jsonPath("$.monate[*].buchungen[*].name", containsInAnyOrder((Object[]) erwartet)));
	}

}
