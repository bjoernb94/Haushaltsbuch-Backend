package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Kategorien anlegen, ändern und ausblenden (KT-2 bis KT-7) über {@code /api/kategorien}. */
@IntegrationTest
class KategorieBearbeitungTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private TransactionOperations transaktion;

	@Autowired
	private Clock clock;

	private TestHaushalt haushalt;

	@BeforeEach
	void haushalt() {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
	}

	@Test
	void legtEigeneKategorieAnDieEinVertragBekommt() throws Exception {
		var ergebnis = anlegen(haushalt, neue("Haustiere", "AUSGABE", true, true, "BRAUN"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.schluessel").doesNotExist())
				.andExpect(jsonPath("$.name").value("Haustiere"))
				.andExpect(jsonPath("$.art").value("AUSGABE"))
				.andExpect(jsonPath("$.fuerBuchungen").value(true))
				.andExpect(jsonPath("$.fuerVertraege").value(true))
				.andExpect(jsonPath("$.farbe").value("BRAUN"))
				.andExpect(jsonPath("$.ausgeblendet").value(false))
				.andExpect(jsonPath("$.nutzung.buchungen").value(0))
				.andExpect(jsonPath("$.nutzung.vertraege").value(0))
				.andExpect(jsonPath("$.nutzung.regeln").value(0))
				.andExpect(jsonPath("$.nutzung.weitereNichtSichtbare").value(false));
		String id = id(ergebnis);
		ergebnis.andExpect(header().string("Location", endsWith("/api/kategorien/" + id)));

		vertragAnlegen(haushalt, id).andExpect(status().isCreated())
				.andExpect(jsonPath("$.kategorie.name").value("Haustiere"));

		mockMvc.perform(get("/api/kategorien").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[?(@.id == '%s')].nutzung.vertraege".formatted(id)).value(hasItem(1)));
		assertThat(jdbc.sql("SELECT angelegt_von FROM kategorie WHERE id = ?").param(UUID.fromString(id))
				.query(UUID.class).single()).isEqualTo(haushalt.nutzerId());
	}

	@Test
	void nameNurEinmalImHaushaltAuchAusgeblendet() throws Exception {
		TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Urlaub", Kategorieart.AUSGABE, true, false, true);
		TestKategorien.eigene(jdbc, TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT).haushaltId(),
				"Garten");

		anlegen(haushalt, neue("URLAUB", "AUSGABE", true, false, "GRUEN"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("name"))
				.andExpect(jsonPath("$.felder[0].code").value("NameVergeben"));
		anlegen(haushalt, neue("Garten", "AUSGABE", true, false, "GRUEN"))
				.andExpect(status().isCreated());
	}

	/**
	 * Legen zwei gleichzeitig denselben Namen an, sieht die Prüfung den anderen noch nicht; erst der Index
	 * {@code kategorie_name_eindeutig} lehnt ab. Das wird trotzdem der Feldfehler, nicht 409 oder 500.
	 */
	@Test
	void gleichzeitigDerselbeNameIstEinFeldfehler() throws Exception {
		CountDownLatch eingefuegt = new CountDownLatch(1);
		CountDownLatch weiter = new CountDownLatch(1);
		ExecutorService threads = Executors.newFixedThreadPool(2);
		try {
			Future<?> andere = threads.submit(() -> transaktion.executeWithoutResult(status -> {
				TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Urlaub");
				eingefuegt.countDown();
				try {
					weiter.await(30, TimeUnit.SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}));
			assertThat(eingefuegt.await(30, TimeUnit.SECONDS)).isTrue();
			Future<ResultActions> zweite = threads.submit(() -> anlegen(haushalt,
					neue("urlaub", "AUSGABE", true, false, "GRUEN")));
			aufSperreWarten();
			weiter.countDown();
			andere.get(30, TimeUnit.SECONDS);

			zweite.get(30, TimeUnit.SECONDS)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.felder[0].feld").value("name"))
					.andExpect(jsonPath("$.felder[0].code").value("NameVergeben"));
		}
		finally {
			threads.shutdownNow();
		}
	}

	@Test
	void pruefungenBeimAnlegen() throws Exception {
		anlegen(haushalt, """
				{"name": "  ", "art": "AUSGABE", "fuerBuchungen": true, "fuerVertraege": false, "farbe": null}""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'name')].code").value(hasItem("NotNull")))
				.andExpect(jsonPath("$.felder[?(@.feld == 'farbe')].code").value(hasItem("NotNull")));
		anlegen(haushalt, neue("x".repeat(101), "AUSGABE", true, false, "GRUEN"))
				.andExpect(jsonPath("$.felder[0].code").value("Size"));
		anlegen(haushalt, neue("Nichts", "AUSGABE", false, false, "GRUEN"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("fuerBuchungen"))
				.andExpect(jsonPath("$.felder[0].code").value("MindestensEineVerwendung"));
		anlegen(haushalt, neue("Zinsen", "EINNAHME", true, true, "GRUEN"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("art"))
				.andExpect(jsonPath("$.felder[0].code").value("VertraegeNurBeiAusgabe"));
	}

	/** Höchstens 100 Kategorien, die 15 Standardkategorien und ausgeblendete zählen mit. */
	@Test
	void hoechstensHundertKategorien() throws Exception {
		for (int i = 0; i < 84; i++) {
			TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Kategorie " + i, Kategorieart.AUSGABE, true, false,
					i == 0);
		}
		anlegen(haushalt, neue("Die hundertste", "AUSGABE", true, false, "GRUEN"))
				.andExpect(status().isCreated());

		anlegen(haushalt, neue("Eine zu viel", "AUSGABE", true, false, "GRUEN"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ZU_VIELE_KATEGORIEN"));
	}

	/** Mit dem Schlüssel bleibt der übersetzte Name, auch wenn sich alles andere ändert (KT-2, KT-3). */
	@Test
	void standardkategorieBehaeltMitSchluesselDenUebersetztenNamen() throws Exception {
		UUID wohnen = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.WOHNEN);

		aendern(haushalt, wohnen, aenderung(0, "\"WOHNEN\"", null, "AUSGABE", true, false, "INDIGO", false))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.schluessel").value("WOHNEN"))
				.andExpect(jsonPath("$.name").doesNotExist())
				.andExpect(jsonPath("$.fuerVertraege").value(false))
				.andExpect(jsonPath("$.farbe").value("INDIGO"));
	}

	/** Ein eigener Name ersetzt den Schlüssel endgültig (KT-2); zurück geht es nicht. */
	@Test
	void eigenerNameErsetztDenSchluessel() throws Exception {
		UUID wohnen = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.WOHNEN);

		aendern(haushalt, wohnen, aenderung(0, null, "Miete", "AUSGABE", true, true, "BLAU", false))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.schluessel").doesNotExist())
				.andExpect(jsonPath("$.name").value("Miete"));

		aendern(haushalt, wohnen, aenderung(1, "\"WOHNEN\"", null, "AUSGABE", true, true, "BLAU", false))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("schluessel"))
				.andExpect(jsonPath("$.felder[0].code").value("SchluesselPasstNicht"));
	}

	@Test
	void genauEinsVonSchluesselUndName() throws Exception {
		UUID wohnen = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.WOHNEN);

		aendern(haushalt, wohnen, aenderung(0, "\"WOHNEN\"", "Wohnen", "AUSGABE", true, true, "BLAU", false))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("name"))
				.andExpect(jsonPath("$.felder[0].code").value("SchluesselOderName"));
		aendern(haushalt, wohnen, aenderung(0, null, null, "AUSGABE", true, true, "BLAU", false))
				.andExpect(jsonPath("$.felder[0].code").value("SchluesselOderName"));
		aendern(haushalt, wohnen, aenderung(0, "\"GEHALT\"", null, "AUSGABE", true, true, "BLAU", false))
				.andExpect(jsonPath("$.felder[0].feld").value("schluessel"))
				.andExpect(jsonPath("$.felder[0].code").value("SchluesselPasstNicht"));
	}

	@Test
	void eigenenNamenBehaltenOderAendern() throws Exception {
		UUID garten = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Garten");
		TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Urlaub");

		aendern(haushalt, garten, aenderung(0, null, "GARTEN", "AUSGABE", true, true, "OLIV", false))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("GARTEN"));
		aendern(haushalt, garten, aenderung(1, null, "urlaub", "AUSGABE", true, true, "OLIV", false))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("name"))
				.andExpect(jsonPath("$.felder[0].code").value("NameVergeben"));
	}

	/**
	 * Eine Verwendung, die Verträge brauchen, lässt sich nicht abwählen, und die Art bleibt Ausgabe (KT-5). Die
	 * Verstöße kommen zusammen mit denen der Aggregatregeln.
	 */
	@Test
	void verwendungFuerVertraegeBleibtSolangeVertraegeSieNutzen() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		vertragAnlegen(haushalt, versicherung.toString()).andExpect(status().isCreated());

		aendern(haushalt, versicherung, aenderung(0, "\"VERSICHERUNG\"", null, "EINNAHME", true, false, "TUERKIS",
				false))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder.length()").value(1))
				.andExpect(jsonPath("$.felder[0].feld").value("fuerVertraege"))
				.andExpect(jsonPath("$.felder[0].code").value("VerwendungGebraucht"));
		aendern(haushalt, versicherung, aenderung(0, "\"VERSICHERUNG\"", null, "EINNAHME", true, true, "TUERKIS",
				false))
				.andExpect(jsonPath("$.felder[0].feld").value("art"))
				.andExpect(jsonPath("$.felder[0].code").value("VertraegeNurBeiAusgabe"));
		aendern(haushalt, versicherung, aenderung(0, "\"VERSICHERUNG\"", null, "AUSGABE", false, true, "TUERKIS",
				false))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fuerBuchungen").value(false))
				.andExpect(jsonPath("$.nutzung.vertraege").value(1));
	}

	/** Ausgeblendet: nicht neu zuordenbar, der Vertrag mit ihr lässt sich weiter speichern (KT-6). */
	@Test
	void ausgeblendeteKategorieBleibtAmVertrag() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		String vertrag = id(vertragAnlegen(haushalt, versicherung.toString()));

		aendern(haushalt, versicherung, aenderung(0, "\"VERSICHERUNG\"", null, "AUSGABE", true, true, "TUERKIS",
				true))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ausgeblendet").value(true));

		vertragAnlegen(haushalt, versicherung.toString())
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("kategorieId"))
				.andExpect(jsonPath("$.felder[0].code").value("Unbekannt"));
		mockMvc.perform(put("/api/vertraege/{id}", vertrag).with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(vertrag(versicherung.toString()).replaceFirst("\\{", "{\"version\": 0, ")
								.replace("\"notiz\": null", "\"notiz\": \"weiter\", \"unterbrechungIds\": []")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kategorie.id").value(versicherung.toString()));
	}

	@Test
	void veralteteVersionIstEinKonflikt() throws Exception {
		UUID garten = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Garten");
		aendern(haushalt, garten, aenderung(0, null, "Garten", "AUSGABE", true, true, "GRUEN", false))
				.andExpect(status().isOk());

		aendern(haushalt, garten, aenderung(0, null, "Garten", "AUSGABE", true, true, "BLAU", false))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	/** Trennung der Haushalte: Die Kategorie eines anderen Haushalts gibt es nicht, auch nicht zum Ändern. */
	@Test
	void kategorieEinesAnderenHaushaltsNichtGefunden() throws Exception {
		var anderer = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID fremde = TestKategorien.eigene(jdbc, anderer.haushaltId(), "Fremd");

		aendern(haushalt, fremde, aenderung(0, null, "Meins", "AUSGABE", true, true, "GRUEN", false))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		aendern(haushalt, UUID.randomUUID(), aenderung(0, null, "Meins", "AUSGABE", true, true, "GRUEN", false))
				.andExpect(status().isNotFound());
		assertThat(jdbc.sql("SELECT name FROM kategorie WHERE id = ?").param(fremde).query(String.class).single())
				.isEqualTo("Fremd");
	}

	/** Alle Mitglieder dürfen den Katalog bearbeiten (HK-1), auch mit nur der Finanzübersicht. */
	@Test
	void jedesMitgliedMitFinanzuebersichtDarfBearbeiten() throws Exception {
		var finanzen = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		var weiteres = finanzen.weiteresMitglied(jdbc);

		anlegen(weiteres, neue("Sparen", "UMBUCHUNG", true, false, "GRAU"))
				.andExpect(status().isCreated());
	}

	@Test
	void ohneVertragsUndFinanzuebersichtVerboten() throws Exception {
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		anlegen(ohne, neue("Sparen", "UMBUCHUNG", true, false, "GRAU"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	private static String neue(String name, String art, boolean fuerBuchungen, boolean fuerVertraege, String farbe) {
		return """
				{"name": "%s", "art": "%s", "fuerBuchungen": %s, "fuerVertraege": %s, "farbe": "%s"}"""
				.formatted(name, art, fuerBuchungen, fuerVertraege, farbe);
	}

	/** {@code schluessel} als JSON (mit Anführungszeichen) oder {@code null}, {@code name} als Text oder {@code null}. */
	private static String aenderung(long version, String schluessel, String name, String art, boolean fuerBuchungen,
			boolean fuerVertraege, String farbe, boolean ausgeblendet) {
		return """
				{"version": %d, "schluessel": %s, "name": %s, "art": "%s", "fuerBuchungen": %s, "fuerVertraege": %s,
				 "farbe": "%s", "ausgeblendet": %s}"""
				.formatted(version, schluessel, name == null ? "null" : "\"" + name + "\"", art, fuerBuchungen,
						fuerVertraege, farbe, ausgeblendet);
	}

	private ResultActions anlegen(TestHaushalt als, String body) throws Exception {
		return mockMvc.perform(post("/api/kategorien").with(csrf()).with(als.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions aendern(TestHaushalt als, UUID id, String body) throws Exception {
		return mockMvc.perform(put("/api/kategorien/{id}", id).with(csrf()).with(als.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	/** Ein monatliches Abo seit einem Jahr. */
	private String vertrag(String kategorieId) {
		String beginn = LocalDate.now(clock).minusYears(1).toString();
		return """
				{"anbieter": "Tierversicherung", "bezeichnung": null, "kategorieId": "%s", "vertragsnummer": null,
				 "waehrung": "EUR", "preise": [{"gueltigAb": "%s", "betrag": "9.99"}], "zahlweise": "MONATLICH",
				 "zahlungsweg": "KREDITKARTE", "einmalkosten": [], "preissteigerung": null, "preisgarantieBis": null,
				 "erinnerungSonderkuendigung": false, "kuendbar": true, "beginn": "%s", "laufzeitende": null,
				 "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 0, "gekuendigtZum": null,
				 "notiz": null}""".formatted(kategorieId, beginn, beginn);
	}

	private ResultActions vertragAnlegen(TestHaushalt als, String kategorieId) throws Exception {
		return mockMvc.perform(post("/api/vertraege").with(csrf()).with(als.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(vertrag(kategorieId)));
	}

	private static String id(ResultActions ergebnis) throws Exception {
		String json = ergebnis.andReturn().getResponse().getContentAsString();
		return com.jayway.jsonpath.JsonPath.read(json, "$.id");
	}

	/** Bis eine andere Verbindung auf eine Sperre wartet, hier das Anlegen auf den Eintrag im Index. */
	private void aufSperreWarten() throws InterruptedException {
		long bis = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (jdbc.sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()"
						+ " AND wait_event_type = 'Lock'")
				.query(Long.class).single() == 0) {
			if (System.nanoTime() > bis) {
				fail("Creating the category does not wait for the other transaction.");
			}
			Thread.sleep(20);
		}
	}

}
