package de.bochmann.haushaltsbuch.finanzen.buchung;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Buchungen von Hand erfassen, ändern und löschen (BE, BU) und den eingegebenen Kontostand korrigieren (KB-7). */
@IntegrationTest
class BuchungControllerTests {

	private static final AtomicLong KONTONUMMERN = new AtomicLong(1);

	/** Wie das {@code Clock}-Bean, das in Tests die echte Zeit hat. */
	private static final LocalDate HEUTE = LocalDate.now(ZoneId.of("Europe/Berlin"));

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

	private static String json(String wert) {
		return wert == null ? "null" : "\"" + wert + "\"";
	}

	private String konto(TestHaushalt als, String waehrung) throws Exception {
		String body = """
				{"bankSchluessel": "ING", "bankName": null, "name": "Haushaltskonto", "kontotyp": "GIROKONTO",
				 "waehrung": "%s", "iban": "%s", "zinssatz": null}
				""".formatted(waehrung, Testibans.deutsch(Testibans.ING, KONTONUMMERN.getAndIncrement()));
		String antwort = mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf()).with(als.anmeldung())
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(antwort, "$.id");
	}

	private String konto() throws Exception {
		return konto(haushalt, "EUR");
	}

	private static String buchung(String richtung, String betrag, LocalDate datum, String name,
			String verwendungszweck, String kontostandDavor) {
		return """
				{"richtung": %s, "betrag": %s, "datum": %s, "name": %s, "verwendungszweck": %s, "kontostandDavor": %s}
				""".formatted(json(richtung), json(betrag), json(datum == null ? null : datum.toString()), json(name),
				json(verwendungszweck), json(kontostandDavor));
	}

	private static String aenderung(long version, String richtung, String betrag, LocalDate datum, String name,
			String verwendungszweck) {
		return """
				{"version": %d, "richtung": %s, "betrag": %s, "datum": %s, "name": %s, "verwendungszweck": %s}
				""".formatted(version, json(richtung), json(betrag), json(datum.toString()), json(name),
				json(verwendungszweck));
	}

	private ResultActions erfassen(TestHaushalt als, String kontoId, String body) throws Exception {
		return mockMvc.perform(post("/api/finanzen/bankkonten/{id}/buchungen", kontoId).with(csrf())
				.with(als.anmeldung()).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** Erfasst und liefert die ID. */
	private String erfasst(String kontoId, String body) throws Exception {
		String antwort = erfassen(haushalt, kontoId, body).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(antwort, "$.id");
	}

	/** Die erste Buchung eines Kontos: Ausgabe über 42,00 vorgestern, mit Kontostand davor. */
	private String ersteBuchung(String kontoId, String kontostandDavor) throws Exception {
		return erfasst(kontoId, buchung("AUSGABE", "42", HEUTE.minusDays(2), "Konzertkarten", null, kontostandDavor));
	}

	private ResultActions aendern(TestHaushalt als, String kontoId, String id, String body) throws Exception {
		return mockMvc.perform(put("/api/finanzen/bankkonten/{konto}/buchungen/{id}", kontoId, id).with(csrf())
				.with(als.anmeldung()).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions loeschen(TestHaushalt als, String kontoId, String id, long version) throws Exception {
		return mockMvc.perform(delete("/api/finanzen/bankkonten/{konto}/buchungen/{id}", kontoId, id)
				.param("version", String.valueOf(version)).with(csrf()).with(als.anmeldung()));
	}

	private ResultActions loeschvorschau(TestHaushalt als, String kontoId, String id) throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{konto}/buchungen/{id}/loeschvorschau", kontoId, id)
				.with(als.anmeldung()));
	}

	private ResultActions abrufen(String kontoId) throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{id}", kontoId).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
	}

	private ResultActions kontoAendern(String kontoId, long version, String waehrung, String kontostand)
			throws Exception {
		String body = """
				{"version": %d, "bankSchluessel": "ING", "bankName": null, "name": "Haushaltskonto",
				 "kontotyp": "GIROKONTO", "waehrung": "%s", "iban": "%s", "zinssatz": null, "kontostand": %s}
				""".formatted(version, waehrung, iban(kontoId), json(kontostand));
		return mockMvc.perform(put("/api/finanzen/bankkonten/{id}", kontoId).with(csrf()).with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private String iban(String kontoId) {
		return jdbc.sql("SELECT iban FROM bankkonto WHERE id = ?").param(UUID.fromString(kontoId)).query(String.class)
				.single();
	}

	/** Wie der Import (#325) sie anlegen wird: aus einem Kontoauszug, mit dem Namen laut Bank. */
	private String importiert(String kontoId, String betrag, LocalDate datum, String nameLautBank,
			String verwendungszweck) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name_laut_bank, verwendungszweck,
				    herkunft, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, ?, ?, ?, 'IMPORT', 0, now(), now())""")
				.params(id, haushalt.haushaltId(), UUID.fromString(kontoId), datum, new java.math.BigDecimal(betrag),
						nameLautBank, verwendungszweck)
				.update();
		return id.toString();
	}

	private long anzahl(String tabelle, String kontoId) {
		return jdbc.sql("SELECT count(*) FROM " + tabelle + " WHERE bankkonto_id = ?")
				.param(UUID.fromString(kontoId)).query(Long.class).single();
	}

	private void feldfehler(ResultActions antwort, String feld, String code) throws Exception {
		antwort.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value(feld))
				.andExpect(jsonPath("$.felder[0].code").value(code));
	}

	// --- Erfassen ---

	/** BE-6: Die erste Buchung fragt nach dem Kontostand davor, er wird zum Anfangsbestand am Vortag. */
	@Test
	void erfasstErsteBuchungMitKontostandDavor() throws Exception {
		String kontoId = konto();
		LocalDate datum = HEUTE.minusDays(2);

		erfassen(haushalt, kontoId, buchung("AUSGABE", "42", datum, "Konzertkarten", "Reihe 3", "1250"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.bankkontoId").value(kontoId))
				.andExpect(jsonPath("$.herkunft").value("VON_HAND"))
				.andExpect(jsonPath("$.richtung").value("AUSGABE"))
				.andExpect(jsonPath("$.betrag").value("42.00"))
				.andExpect(jsonPath("$.betragMitVorzeichen").value("-42.00"))
				.andExpect(jsonPath("$.datum").value(datum.toString()))
				.andExpect(jsonPath("$.name").value("Konzertkarten"))
				.andExpect(jsonPath("$.nameLautBank").isEmpty())
				.andExpect(jsonPath("$.verwendungszweck").value("Reihe 3"));

		abrufen(kontoId)
				.andExpect(jsonPath("$.kontostand.wert").value("1208.00"))
				.andExpect(jsonPath("$.kontostand.waehrung").value("EUR"))
				.andExpect(jsonPath("$.stand").isEmpty())
				.andExpect(jsonPath("$.buchungenVonHand").value(1))
				.andExpect(jsonPath("$.anzahlBuchungen").value(1))
				.andExpect(jsonPath("$.waehrungAenderbar").value(false))
				.andExpect(jsonPath("$.buchungsstand").value(1))
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.ersterBuchungstag").value(datum.toString()))
				.andExpect(jsonPath("$.abgedeckteZeitraeume", hasSize(0)))
				.andExpect(jsonPath("$.eingegebenerKontostand.datum").value(datum.minusDays(1).toString()))
				.andExpect(jsonPath("$.eingegebenerKontostand.betrag").value("1250.00"));
		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[0].bankkonten[0].kontostand.wert").value("1208.00"))
				.andExpect(jsonPath("$[0].bankkonten[0].buchungenVonHand").value(1));
	}

	/** KS-10: Jede weitere Buchung zählt sofort, Einnahmen positiv; der Anfangsbestand bleibt. */
	@Test
	void weitereBuchungenZaehlenImKontostand() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "-82.80");

		erfassen(haushalt, kontoId, buchung("EINNAHME", "100.5", HEUTE, "Erstattung", null, null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.betrag").value("100.50"))
				.andExpect(jsonPath("$.betragMitVorzeichen").value("100.50"));

		abrufen(kontoId)
				.andExpect(jsonPath("$.kontostand.wert").value("-24.30"))
				.andExpect(jsonPath("$.buchungenVonHand").value(2))
				.andExpect(jsonPath("$.buchungsstand").value(2))
				.andExpect(jsonPath("$.eingegebenerKontostand.betrag").value("-82.80"));
	}

	@Test
	void ersteBuchungBrauchtKontostandDavor() throws Exception {
		feldfehler(erfassen(haushalt, konto(), buchung("AUSGABE", "42", HEUTE, "Konzertkarten", null, null)),
				"kontostandDavor", "NotNull");
	}

	@Test
	void weitereBuchungNimmtKeinenKontostandDavor() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "5", HEUTE, "Kaffee", null, "1000")),
				"kontostandDavor", "NichtAenderbar");
	}

	@Test
	void datumNichtInDerZukunft() throws Exception {
		feldfehler(erfassen(haushalt, konto(), buchung("AUSGABE", "42", HEUTE.plusDays(1), "Konzertkarten", null,
				"1250")), "datum", "DatumInZukunft");
	}

	/** Alles vor dem ersten Buchungstag steckt schon im Anfangsbestand. */
	@Test
	void datumNichtVorDemErstenBuchungstag() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		erfassen(haushalt, kontoId, buchung("AUSGABE", "5", HEUTE.minusDays(3), "Kaffee", null, null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("datum"))
				.andExpect(jsonPath("$.felder[0].code").value("VorErstemBuchungstag"))
				.andExpect(jsonPath("$.felder[0].parameter.ab").value(HEUTE.minusDays(2).toString()));
		erfassen(haushalt, kontoId, buchung("AUSGABE", "5", HEUTE.minusDays(2), "Kaffee", null, null))
				.andExpect(status().isCreated());
	}

	/** BE-4: ohne Vorzeichen, größer 0, höchstens zwei Nachkommastellen. */
	@Test
	void betragOhneVorzeichenUndGroesserNull() throws Exception {
		String kontoId = konto();

		erfassen(haushalt, kontoId, buchung("AUSGABE", "-42", HEUTE, "Konzertkarten", null, "1250"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'betrag')].code",
						org.hamcrest.Matchers.containsInAnyOrder("OhneVorzeichen", "Positive")));
		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "0", HEUTE, "Konzertkarten", null, "1250")),
				"betrag", "Positive");
		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "1.005", HEUTE, "Konzertkarten", null, "1250")),
				"betrag", "Digits");
		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "+42", HEUTE, "Konzertkarten", null, "1250")),
				"betrag", "Dezimalzahl");
	}

	@Test
	void pflichtfelder() throws Exception {
		String kontoId = konto();

		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "42", HEUTE, " ", null, "1250")), "name",
				"NotNull");
		feldfehler(erfassen(haushalt, kontoId, buchung(null, "42", HEUTE, "Konzertkarten", null, "1250")),
				"richtung", "NotNull");
		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "42", null, "Konzertkarten", null, "1250")),
				"datum", "NotNull");
		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "42", HEUTE, "x".repeat(201), null, "1250")),
				"name", "Size");
		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "42", HEUTE, "Konzertkarten", "x".repeat(501),
				"1250")), "verwendungszweck", "Size");
	}

	/** Der Kontostand davor darf im Minus sein, beide Beträge nur mit den Stellen der Währung des Kontos. */
	@Test
	void nachkommastellenDerWaehrung() throws Exception {
		String kontoId = konto(haushalt, "ISK");

		erfassen(haushalt, kontoId, buchung("AUSGABE", "12.5", HEUTE, "Kaffee", null, "-100.5"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(2)))
				.andExpect(jsonPath("$.felder[?(@.feld == 'betrag')].code").value("Nachkommastellen"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'kontostandDavor')].code").value("Nachkommastellen"));
		erfassen(haushalt, kontoId, buchung("AUSGABE", "12", HEUTE, "Kaffee", null, "-100"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.betrag").value("12"));
	}

	/** KB-4 aus #319: Mit Buchungen ist die Währung gesperrt. */
	@Test
	void buchungSperrtDieWaehrung() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		feldfehler(kontoAendern(kontoId, 0, "CHF", "1250"), "waehrung", "NichtAenderbar");
	}

	/** Der Buchungsstand erhöht nicht die Version: Wer das Konto bearbeitet, bekommt keinen Konflikt. */
	@Test
	void buchungErhoehtNichtDieVersionDesKontos() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		kontoAendern(kontoId, 0, "EUR", "1250")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.buchungsstand").value(1));
	}

	// --- Ändern ---

	/** BU-2: Eine Buchung von Hand ist ganz änderbar, der Kontostand wird neu berechnet. */
	@Test
	void aendertBuchungVonHand() throws Exception {
		String kontoId = konto();
		String id = ersteBuchung(kontoId, "1250");

		aendern(haushalt, kontoId, id, aenderung(0, "EINNAHME", "50", HEUTE, "Rückzahlung", "Danke"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.richtung").value("EINNAHME"))
				.andExpect(jsonPath("$.betragMitVorzeichen").value("50.00"))
				.andExpect(jsonPath("$.datum").value(HEUTE.toString()))
				.andExpect(jsonPath("$.name").value("Rückzahlung"))
				.andExpect(jsonPath("$.verwendungszweck").value("Danke"));

		// Der Tag des eingegebenen Kontostands bleibt, auch wenn die erste Buchung später liegt.
		abrufen(kontoId)
				.andExpect(jsonPath("$.kontostand.wert").value("1300.00"))
				.andExpect(jsonPath("$.buchungsstand").value(2))
				.andExpect(jsonPath("$.ersterBuchungstag").value(HEUTE.minusDays(2).toString()))
				.andExpect(jsonPath("$.eingegebenerKontostand.datum").value(HEUTE.minusDays(3).toString()));
	}

	@Test
	void aendernPrueftWieErfassen() throws Exception {
		String kontoId = konto();
		String id = ersteBuchung(kontoId, "1250");

		feldfehler(aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "42", HEUTE.minusDays(3), "Konzertkarten",
				null)), "datum", "VorErstemBuchungstag");
		feldfehler(aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "42", HEUTE.plusDays(1), "Konzertkarten",
				null)), "datum", "DatumInZukunft");
		feldfehler(aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "42", HEUTE, null, null)), "name",
				"NotNull");
		feldfehler(aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "-42", HEUTE, "Konzertkarten", null)
				.replace("\"-42\"", "\"0\"")), "betrag", "Positive");
	}

	@Test
	void aendernMitVeralteterVersionKonflikt() throws Exception {
		String kontoId = konto();
		String id = ersteBuchung(kontoId, "1250");
		aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "43", HEUTE, "Konzertkarten", null))
				.andExpect(status().isOk());

		aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "44", HEUTE, "Konzertkarten", null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	/** BU-4, BU-5: Bei einer Buchung aus einem Auszug ist nur der Name änderbar, leer stellt den der Bank wieder her. */
	@Test
	void importierteBuchungNurNameAenderbar() throws Exception {
		String kontoId = konto();
		LocalDate datum = HEUTE.minusDays(5);
		String id = importiert(kontoId, "-23.45", datum, "REWE MARKT GMBH", "EC 1234");

		aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "23.45", datum, "Wocheneinkauf", "EC 1234"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.herkunft").value("IMPORT"))
				.andExpect(jsonPath("$.name").value("Wocheneinkauf"))
				.andExpect(jsonPath("$.nameLautBank").value("REWE MARKT GMBH"))
				.andExpect(jsonPath("$.version").value(1));
		aendern(haushalt, kontoId, id, aenderung(1, "AUSGABE", "23.45", datum, " ", "EC 1234"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("REWE MARKT GMBH"));

		aendern(haushalt, kontoId, id, aenderung(2, "EINNAHME", "23.4", datum.plusDays(1), "Wocheneinkauf", null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(4)))
				.andExpect(jsonPath("$.felder[*].feld", org.hamcrest.Matchers.containsInAnyOrder("richtung", "betrag",
						"datum", "verwendungszweck")))
				.andExpect(jsonPath("$.felder[*].code", org.hamcrest.Matchers.everyItem(
						org.hamcrest.Matchers.is("NichtAenderbar"))));
	}

	/** BU-6, Tabelle in BU: Eine Buchung aus einem Auszug lässt sich nicht löschen. */
	@Test
	void importierteBuchungNichtLoeschbar() throws Exception {
		String kontoId = konto();
		String id = importiert(kontoId, "-23.45", HEUTE, "REWE MARKT GMBH", null);

		loeschen(haushalt, kontoId, id, 0)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("AUS_KONTOAUSZUG"));
		loeschvorschau(haushalt, kontoId, id)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("AUS_KONTOAUSZUG"));
		assertThat(anzahl("buchung", kontoId)).isOne();
	}

	// --- Löschen ---

	/** BU-3 mit dem Beispiel der Spec: von −124,80 € auf −82,80 €. */
	@Test
	void loeschvorschauNenntKontostandVorherUndNachher() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "-40.80");
		String id = erfasst(kontoId, buchung("AUSGABE", "42", HEUTE, "Konzertkarten", null, null));

		loeschvorschau(haushalt, kontoId, id)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostandVorher.wert").value("-124.80"))
				.andExpect(jsonPath("$.kontostandVorher.waehrung").value("EUR"))
				.andExpect(jsonPath("$.kontostandNachher.wert").value("-82.80"));
		abrufen(kontoId).andExpect(jsonPath("$.buchungsstand").value(2));
	}

	@Test
	void loeschtBuchung() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "-40.80");
		String id = erfasst(kontoId, buchung("AUSGABE", "42", HEUTE, "Konzertkarten", null, null));

		loeschen(haushalt, kontoId, id, 0).andExpect(status().isNoContent());

		abrufen(kontoId)
				.andExpect(jsonPath("$.kontostand.wert").value("-82.80"))
				.andExpect(jsonPath("$.anzahlBuchungen").value(1))
				.andExpect(jsonPath("$.buchungsstand").value(3));
		loeschen(haushalt, kontoId, id, 0).andExpect(status().isNotFound());
	}

	/** Ohne Import entfällt mit der letzten Buchung auch der eingegebene Kontostand; die nächste fragt neu. */
	@Test
	void letzteBuchungNimmtDenEingegebenenKontostandMit() throws Exception {
		String kontoId = konto();
		String id = ersteBuchung(kontoId, "1250");

		loeschvorschau(haushalt, kontoId, id)
				.andExpect(jsonPath("$.kontostandVorher.wert").value("1208.00"))
				.andExpect(jsonPath("$.kontostandNachher").isEmpty());
		loeschen(haushalt, kontoId, id, 0).andExpect(status().isNoContent());

		assertThat(anzahl("bankkonto_kontostand", kontoId)).isZero();
		abrufen(kontoId)
				.andExpect(jsonPath("$.kontostand").isEmpty())
				.andExpect(jsonPath("$.buchungenVonHand").value(0))
				.andExpect(jsonPath("$.anzahlBuchungen").value(0))
				.andExpect(jsonPath("$.waehrungAenderbar").value(true))
				.andExpect(jsonPath("$.ersterBuchungstag").isEmpty())
				.andExpect(jsonPath("$.eingegebenerKontostand").isEmpty());
		feldfehler(erfassen(haushalt, kontoId, buchung("AUSGABE", "42", HEUTE.minusDays(10), "Kaffee", null, null)),
				"kontostandDavor", "NotNull");
	}

	@Test
	void loeschenMitVeralteterVersionKonflikt() throws Exception {
		String kontoId = konto();
		String id = ersteBuchung(kontoId, "1250");
		aendern(haushalt, kontoId, id, aenderung(0, "AUSGABE", "43", HEUTE, "Konzertkarten", null))
				.andExpect(status().isOk());

		loeschen(haushalt, kontoId, id, 0)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
		assertThat(anzahl("buchung", kontoId)).isOne();
	}

	/** KB-6: Das Konto nimmt Buchungen und bekannten Kontostand mit. */
	@Test
	void kontoLoeschenLoeschtBuchungen() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		mockMvc.perform(delete("/api/finanzen/bankkonten/{id}", kontoId).param("version", "0").with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isNoContent());

		assertThat(anzahl("buchung", kontoId)).isZero();
		assertThat(anzahl("bankkonto_kontostand", kontoId)).isZero();
	}

	// --- Eingegebener Kontostand (KB-7) ---

	/** Der Tag bleibt, der Anfangsbestand und damit der Kontostand ändern sich; die Version des Kontos nicht. */
	@Test
	void korrigiertEingegebenenKontostand() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		kontoAendern(kontoId, 0, "EUR", "1300.5")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.kontostand.wert").value("1258.50"))
				.andExpect(jsonPath("$.buchungsstand").value(2))
				.andExpect(jsonPath("$.eingegebenerKontostand.datum").value(HEUTE.minusDays(3).toString()))
				.andExpect(jsonPath("$.eingegebenerKontostand.betrag").value("1300.50"));
		abrufen(kontoId).andExpect(jsonPath("$.kontostand.wert").value("1258.50"));
	}

	/** Zusammen mit anderen Angaben: Die Version steigt einmal, der Buchungsstand auch. */
	@Test
	void korrigiertKontostandUndAngaben() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		mockMvc.perform(put("/api/finanzen/bankkonten/{id}", kontoId).with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON).content("""
								{"version": 0, "bankSchluessel": "ING", "bankName": null, "name": "Neu",
								 "kontotyp": "GIROKONTO", "waehrung": "EUR", "iban": "%s", "zinssatz": null,
								 "kontostand": "0"}
								""".formatted(iban(kontoId))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Neu"))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.buchungsstand").value(2))
				.andExpect(jsonPath("$.kontostand.wert").value("-42.00"));
	}

	@Test
	void kontostandPflichtWennEingegeben() throws Exception {
		String kontoId = konto();
		ersteBuchung(kontoId, "1250");

		feldfehler(kontoAendern(kontoId, 0, "EUR", null), "kontostand", "NotNull");
	}

	/** Ohne eingegebenen Kontostand gibt es nichts zu korrigieren. */
	@Test
	void kontostandOhneEingegebenenNichtAenderbar() throws Exception {
		feldfehler(kontoAendern(konto(), 0, "EUR", "100"), "kontostand", "NichtAenderbar");
	}

	// --- Zugriff ---

	/** Pflicht-Test zur Trennung der Haushalte: Konto und Buchungen eines anderen Haushalts sind „nicht gefunden“. */
	@Test
	void buchungEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String kontoId = konto();
		String id = ersteBuchung(kontoId, "1250");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		erfassen(fremder, kontoId, buchung("AUSGABE", "1", HEUTE, "Fremd", null, "0"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		aendern(fremder, kontoId, id, aenderung(0, "AUSGABE", "1", HEUTE, "Fremd", null))
				.andExpect(status().isNotFound());
		loeschvorschau(fremder, kontoId, id).andExpect(status().isNotFound());
		loeschen(fremder, kontoId, id, 0).andExpect(status().isNotFound());
		// Auch unter einem eigenen Konto des anderen Haushalts gibt es die Buchung nicht.
		String eigenesDesFremden = konto(fremder, "EUR");
		aendern(fremder, eigenesDesFremden, id, aenderung(0, "AUSGABE", "1", HEUTE, "Fremd", null))
				.andExpect(status().isNotFound());
		assertThat(anzahl("buchung", kontoId)).isOne();
	}

	@Test
	void buchungEinesAnderenKontosNichtGefunden() throws Exception {
		String kontoId = konto();
		String id = ersteBuchung(kontoId, "1250");
		String anderesKonto = konto();

		aendern(haushalt, anderesKonto, id, aenderung(0, "AUSGABE", "1", HEUTE, "Anders", null))
				.andExpect(status().isNotFound());
		loeschen(haushalt, anderesKonto, id, 0).andExpect(status().isNotFound());
	}

	/** HR-3: Im sichtbaren eigenen Konto eines anderen Mitglieds bucht nur der Inhaber; ein privates gibt es nicht. */
	@Test
	void kontoEinesAnderenMitglieds() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		String kontoId = konto(anderes, "EUR");
		String body = buchung("AUSGABE", "1", HEUTE, "Kaffee", null, "0");

		erfassen(haushalt, kontoId, body).andExpect(status().isNotFound());
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(kontoId))
				.update();
		erfassen(haushalt, kontoId, body)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		String id = JsonPath.read(erfassen(anderes, kontoId, body).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
		loeschvorschau(haushalt, kontoId, id)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		loeschen(haushalt, kontoId, id, 0).andExpect(status().isForbidden());
		// Ein gemeinsames Konto bucht jeder im Haushalt.
		jdbc.sql("UPDATE bankkonto SET inhaber_nutzer_id = NULL WHERE id = ?").param(UUID.fromString(kontoId))
				.update();
		erfassen(haushalt, kontoId, buchung("AUSGABE", "1", HEUTE, "Kaffee", null, null))
				.andExpect(status().isCreated());
	}

	@Test
	void ohneGebuchteKomponenteVerboten() throws Exception {
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		erfassen(ohne, UUID.randomUUID().toString(), buchung("AUSGABE", "1", HEUTE, "Kaffee", null, "0"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

}
