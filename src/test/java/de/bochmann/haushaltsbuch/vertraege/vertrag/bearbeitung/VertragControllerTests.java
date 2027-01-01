package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class VertragControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private Clock clock;

	private TestHaushalt haushalt;

	/** Standardkategorie {@code VERSICHERUNG} im Katalog von {@link #haushalt}. */
	private UUID versicherung;

	private LocalDate heute;

	@BeforeEach
	void haushalt() {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		heute = LocalDate.now(clock);
	}

	/**
	 * Monatliches Abo ohne Laufzeitende, jederzeit zum Ende des Zahlungsintervalls kündbar. Ohne {@code beginn} seit
	 * einem Jahr im Raster von heute + 9 Tagen: Abbuchung dann, Ende einen Tag vorher. Der Preis gilt ab Beginn.
	 */
	private String abo(String betrag, String beginn, String laufzeitende, Object frist) {
		String ab = json(beginn != null ? beginn : seitEinemJahr());
		return """
				{"anbieter": "Streamingdienst", "bezeichnung": "", "kategorieId": "%s", "vertragsnummer": null,
				 "waehrung": "EUR", "preise": [{"gueltigAb": %s, "betrag": %s}], "zahlweise": "MONATLICH",
				 "zahlungsweg": "KREDITKARTE", "einmalkosten": [], "preissteigerung": null, "preisgarantieBis": null,
				 "erinnerungSonderkuendigung": true, "kuendbar": true, "beginn": %s, "laufzeitende": %s,
				 "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": %s, "gekuendigtZum": null,
				 "notiz": "Familien-Abo"}
				""".formatted(versicherung, ab, json(betrag), ab, json(laufzeitende), frist);
	}

	/** Der Beginn von {@link #abo} ohne {@code beginn}. */
	private String seitEinemJahr() {
		return heute.plusDays(9).minusYears(1).toString();
	}

	/** Ein Datum oder Dezimalwert als JSON-String, {@code null} als {@code null}. */
	private static String json(String wert) {
		return wert == null ? "null" : "\"" + wert + "\"";
	}

	private MockHttpServletRequestBuilder anlegen(String body) {
		return post("/api/vertraege").with(csrf()).with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body);
	}

	@Test
	void legtVertragAnUndAntwortetMitBerechnetenAngaben() throws Exception {
		var antwort = mockMvc.perform(anlegen(abo("13.99", null, null, 0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.anbieter").value("Streamingdienst"))
				.andExpect(jsonPath("$.bezeichnung").doesNotExist())
				.andExpect(jsonPath("$.kategorie.id").value(versicherung.toString()))
				.andExpect(jsonPath("$.kategorie.schluessel").value("VERSICHERUNG"))
				.andExpect(jsonPath("$.kategorie.farbe").value("TUERKIS"))
				.andExpect(jsonPath("$.waehrung").value("EUR"))
				.andExpect(jsonPath("$.betrag").value("13.99"))
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.status").doesNotExist())
				.andExpect(jsonPath("$.berechnet.status").value("AKTIV"))
				.andExpect(jsonPath("$.berechnet.kostenProMonat").value("13.99"))
				.andExpect(jsonPath("$.preise[0].gueltigAb").value(seitEinemJahr()))
				.andExpect(jsonPath("$.preise[0].betrag").value("13.99"))
				.andExpect(jsonPath("$.preise[0].art").value("AKTUELL"))
				.andExpect(jsonPath("$.preise[0].automatisch").value(false))
				.andExpect(jsonPath("$.betragErrechnet").value(false))
				// Beginn im Vorjahr: zwölf Abbuchungen im Jahr.
				.andExpect(jsonPath("$.berechnet.kostenImJahr").value("167.88"))
				.andExpect(jsonPath("$.berechnet.jahr").value(heute.getYear()))
				.andExpect(jsonPath("$.abbuchungAb").doesNotExist())
				.andExpect(jsonPath("$.berechnet.naechsteAbbuchung").doesNotExist())
				.andExpect(jsonPath("$.berechnet.vertragsende").doesNotExist())
				.andExpect(jsonPath("$.berechnet.naechstePreisaenderung").doesNotExist())
				.andExpect(jsonPath("$.berechnet.kuendigung.art").value("MONATLICH_KUENDBAR"))
				.andExpect(jsonPath("$.berechnet.kuendigung.zum").value(heute.plusDays(8).toString()))
				.andReturn().getResponse();

		String id = JsonPath.read(antwort.getContentAsString(), "$.id");
		assertThat(antwort.getHeader("Location")).endsWith("/api/vertraege/" + id);
		assertThat(jdbc.sql("SELECT haushalt_id FROM vertrag WHERE id = ?").param(UUID.fromString(id))
				.query(UUID.class).single()).isEqualTo(haushalt.haushaltId());
	}

	/** Legt ein Abo im Haushalt des Tests an und liefert die Antwort als JSON. */
	private String angelegt() throws Exception {
		return mockMvc.perform(anlegen(abo("13.99", null, null, 0)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
	}

	@Test
	void ruftEigenenVertragAb() throws Exception {
		String angelegt = angelegt();
		String id = JsonPath.read(angelegt, "$.id");

		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(content().json(angelegt, JsonCompareMode.STRICT));
	}

	/** Pflicht-Test zur Trennung der Haushalte: Ein fremder Vertrag ist für andere „nicht gefunden“. */
	@Test
	void vertragEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/vertraege/{id}", id).with(fremder.anmeldung()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	@Test
	void unbekannterVertragNichtGefunden() throws Exception {
		mockMvc.perform(get("/api/vertraege/{id}", UUID.randomUUID()).with(haushalt.anmeldung()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	@Test
	void idOhneUuidFormatUngueltig() throws Exception {
		mockMvc.perform(get("/api/vertraege/{id}", "42").with(haushalt.anmeldung()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void abrufenOhneGebuchteKomponenteVerboten() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(get("/api/vertraege/{id}", id).with(ohne.anmeldung()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	@Test
	void listetVertraegeMitAllenAngaben() throws Exception {
		String angelegt = angelegt();

		mockMvc.perform(get("/api/vertraege").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(content().json("[" + angelegt + "]", JsonCompareMode.STRICT));
	}

	/** Pflicht-Test zur Trennung der Haushalte: Fremde Verträge stehen nicht in der Liste. */
	@Test
	void listeOhneVertraegeAndererHaushalte() throws Exception {
		angelegt();
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/vertraege").with(fremder.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void auflistenOhneGebuchteKomponenteVerboten() throws Exception {
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(get("/api/vertraege").with(ohne.anmeldung()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	@Test
	void uebersichtPasstZurListe() throws Exception {
		String angelegt = mockMvc.perform(anlegen(abo("13.99", null, heute.plusDays(100).toString(), 1)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(get("/api/vertraege/uebersicht").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"laufendeVertraege": 1,
						 "kostenProMonat": {"wert": "13.99", "waehrung": "EUR"},
						 "kostenImJahr": {"wert": "167.88", "waehrung": "EUR"}, "kostenImJahrMitPrognose": false,
						 "einmalkostenImJahr": {"wert": "0.00", "waehrung": "EUR"},
						 "umgerechnet": false, "unvollstaendig": false, "kursVom": null, "jahr": %d,
						 "hatAnteile": false, "hatNichtBegonnene": false,
						 "naechsteKuendigungsfristen": [{"id": "%s", "anbieter": "Streamingdienst", "bezeichnung": null,
						   "betrag": {"wert": "13.99", "waehrung": "EUR"}, "zahlweise": "MONATLICH",
						   "kuendigenBis": "%s", "zum": "%s", "dringend": %s}]}
						""".formatted(heute.getYear(), JsonPath.read(angelegt, "$.id"),
						JsonPath.read(angelegt, "$.berechnet.kuendigung.kuendigenBis"), heute.plusDays(100),
						JsonPath.read(angelegt, "$.berechnet.kuendigung.dringend")), JsonCompareMode.STRICT));
	}

	/** Pflicht-Test zur Trennung der Haushalte: Fremde Verträge zählen nicht mit. */
	@Test
	void uebersichtOhneVertraegeAndererHaushalte() throws Exception {
		angelegt();
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/vertraege/uebersicht").with(fremder.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"laufendeVertraege": 0, "kostenProMonat": {"wert": "0.00", "waehrung": "EUR"},
						 "kostenImJahr": {"wert": "0.00", "waehrung": "EUR"}, "kostenImJahrMitPrognose": false,
						 "einmalkostenImJahr": {"wert": "0.00", "waehrung": "EUR"},
						 "umgerechnet": false, "unvollstaendig": false, "kursVom": null, "jahr": %d,
						 "hatAnteile": false, "hatNichtBegonnene": false, "naechsteKuendigungsfristen": []}
						""".formatted(heute.getYear()), JsonCompareMode.STRICT));
	}

	/** {@code vertrag} (JSON wie aus {@link #abo}) mit eigenem Anteil. */
	private static String mitAnteil(String vertrag, String prozent) {
		return vertrag.replaceFirst("\"zahlungsweg\"", "\"anteilProzent\": " + json(prozent) + ", \"zahlungsweg\"");
	}

	/** 33,3 % von 13,99 € im Monat: 4,66 € (4,65867) je Abbuchung und pro Monat, im Jahr 55,90 € (55,904). */
	@Test
	void geteilterVertragZaehltNurDenAnteil() throws Exception {
		mockMvc.perform(anlegen(mitAnteil(abo("13.99", null, null, 0), "33.3")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.anteilProzent").value("33.3"))
				.andExpect(jsonPath("$.betrag").value("13.99"))
				.andExpect(jsonPath("$.berechnet.kostenProMonat").value("13.99"))
				.andExpect(jsonPath("$.berechnet.eigenerAnteil.betrag").value("4.66"))
				.andExpect(jsonPath("$.berechnet.eigenerAnteil.kostenProMonat").value("4.66"))
				.andExpect(jsonPath("$.berechnet.eigenerAnteil.kostenImJahr").value("55.90"));

		mockMvc.perform(get("/api/vertraege/uebersicht").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kostenProMonat.wert").value("4.66"))
				.andExpect(jsonPath("$.kostenImJahr.wert").value("55.90"))
				.andExpect(jsonPath("$.hatAnteile").value(true));
	}

	@Test
	void ohneAnteilKeinEigenerAnteil() throws Exception {
		mockMvc.perform(anlegen(mitAnteil(abo("13.99", null, null, 0), "100")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.anteilProzent").value("100.0"))
				.andExpect(jsonPath("$.berechnet.eigenerAnteil").doesNotExist());
	}

	@Test
	void prueftAnteil() throws Exception {
		for (var fall : new String[][] {{"0.9", "DecimalMin"}, {"100.1", "DecimalMax"}, {"33.33", "Digits"}}) {
			mockMvc.perform(anlegen(mitAnteil(abo("13.99", null, null, 0), fall[0])))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
					.andExpect(jsonPath("$.felder[0].feld").value("anteilProzent"))
					.andExpect(jsonPath("$.felder[0].code").value(fall[1]));
		}
	}

	/** {@code vertrag} (JSON wie aus {@link #abo}) mit den Einmalkosten {@code eintraege} (JSON-Liste ohne Klammern). */
	private static String mitEinmalkosten(String vertrag, String eintraege) {
		return vertrag.replaceFirst("\"einmalkosten\": \\[\\]", "\"einmalkosten\": [" + eintraege + "]");
	}

	private static String einmalkosten(String bezeichnung, String betrag, String faelligAm) {
		return """
				{"bezeichnung": %s, "betrag": %s, "faelligAm": %s}"""
				.formatted(bezeichnung == null ? "null" : "\"" + bezeichnung + "\"", json(betrag), json(faelligAm));
	}

	@Test
	void einmalkostenAmVertragUndInDerUebersicht() throws Exception {
		String imJahr = LocalDate.of(heute.getYear(), 3, 1).toString();
		String vorjahr = LocalDate.of(heute.getYear() - 1, 3, 1).toString();
		String body = mitEinmalkosten(mitAnteil(abo("13.99", null, null, 0), "50"),
				einmalkosten("Router", "99.99", imJahr) + ", " + einmalkosten(" Anschluss ", "49.00", vorjahr));

		String angelegt = mockMvc.perform(anlegen(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.einmalkosten[0].bezeichnung").value("Anschluss"))
				.andExpect(jsonPath("$.einmalkosten[0].faelligAm").value(vorjahr))
				.andExpect(jsonPath("$.einmalkosten[1].bezeichnung").value("Router"))
				.andExpect(jsonPath("$.einmalkosten[1].betrag").value("99.99"))
				.andExpect(jsonPath("$.berechnet.einmalkosten").value("148.99"))
				// Laufende Kosten ohne Einmalkosten.
				.andExpect(jsonPath("$.berechnet.kostenImJahr").value("167.88"))
				.andExpect(jsonPath("$.berechnet.eigenerAnteil.kostenImJahr").value("83.94"))
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(get("/api/vertraege/{id}", JsonPath.<String>read(angelegt, "$.id")).with(haushalt.anmeldung()))
				.andExpect(content().json(angelegt, JsonCompareMode.STRICT));
		// Nur der im Jahr fällige Eintrag, zur Hälfte: 99,99 × 50 % = 49,995 → 50,00.
		mockMvc.perform(get("/api/vertraege/uebersicht").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.einmalkostenImJahr.wert").value("50.00"))
				.andExpect(jsonPath("$.kostenImJahr.wert").value("83.94"));
	}

	@Test
	void ohneEinmalkostenSummeNull() throws Exception {
		mockMvc.perform(anlegen(abo("13.99", null, null, 0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.einmalkosten", hasSize(0)))
				.andExpect(jsonPath("$.berechnet.einmalkosten").value("0.00"));
	}

	/** Pflichttexte aus Leerzeichen gelten als fehlend. */
	@Test
	void bereinigtTexte() throws Exception {
		mockMvc.perform(anlegen(mitEinmalkosten(abo("13.99", null, null, 0), einmalkosten(" Router ", "10.00", "2026-01-01"))
						.replace("\"Streamingdienst\"", "\"  Streamingdienst \"")
						.replace("\"vertragsnummer\": null", "\"vertragsnummer\": \"  \"")
						.replace("\"Familien-Abo\"", "\" Familien-Abo\"")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.anbieter").value("Streamingdienst"))
				.andExpect(jsonPath("$.bezeichnung").value(nullValue()))
				.andExpect(jsonPath("$.vertragsnummer").value(nullValue()))
				.andExpect(jsonPath("$.notiz").value("Familien-Abo"))
				.andExpect(jsonPath("$.einmalkosten[0].bezeichnung").value("Router"));

		mockMvc.perform(anlegen(abo("13.99", null, null, 0).replace("\"Streamingdienst\"", "\"  \"")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("anbieter"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	/** Ein {@code PUT} ohne das Feld löscht nicht still alle Einmalkosten, sondern wird abgelehnt. */
	@Test
	void einmalkostenPflicht() throws Exception {
		mockMvc.perform(anlegen(abo("13.99", null, null, 0).replace("\"einmalkosten\": [], ", "")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("einmalkosten"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	/** Die Fehler hängen an der Zeile in der Reihenfolge der Anfrage. */
	@Test
	void prueftEinmalkosten() throws Exception {
		String eintraege = String.join(", ", einmalkosten(" ", "10.00", "2026-01-01"),
				einmalkosten("Router", "0.00", "2026-01-01"), einmalkosten("Router", "10.00", null),
				einmalkosten("Router", "10.001", "2026-01-01"), einmalkosten("x".repeat(201), "10.00", "1899-12-31"),
				einmalkosten("Router", null, "2026-01-01"));

		mockMvc.perform(anlegen(mitEinmalkosten(abo("13.99", null, null, 0), eintraege)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'einmalkosten[0].bezeichnung')].code").value("NotNull"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'einmalkosten[1].betrag')].code").value("Positive"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'einmalkosten[2].faelligAm')].code").value("NotNull"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'einmalkosten[3].betrag')].code").value("Digits"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'einmalkosten[4].bezeichnung')].code").value("Size"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'einmalkosten[4].faelligAm')].code").value("PlausiblesDatum"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'einmalkosten[5].betrag')].code").value("NotNull"))
				.andExpect(jsonPath("$.felder", hasSize(7)));
	}

	@Test
	void hoechstens100Einmalkosten() throws Exception {
		String eintraege = String.join(", ", Collections.nCopies(101, einmalkosten("Router", "1.00", "2026-01-01")));

		mockMvc.perform(anlegen(mitEinmalkosten(abo("13.99", null, null, 0), eintraege)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("einmalkosten"))
				.andExpect(jsonPath("$.felder[0].code").value("Size"));
	}

	/** {@code vertrag} (JSON wie aus {@link #abo}) mit der Preissteigerung {@code regel} (JSON-Objekt). */
	private static String mitSteigerung(String vertrag, String regel) {
		return vertrag.replaceFirst("\"preissteigerung\": null", "\"preissteigerung\": " + regel);
	}

	@Test
	void preissteigerungMitPrognose() throws Exception {
		String regel = """
				{"art": "PROZENT", "prozent": "10", "betrag": null, "rhythmus": "JAEHRLICH", "naechsteAm": "%s"}"""
				.formatted(heute.plusMonths(2));

		String angelegt = mockMvc.perform(anlegen(mitSteigerung(abo("10.00", null, null, 0), regel)
						.replace("\"preisgarantieBis\": null", "\"preisgarantieBis\": \"" + heute.plusMonths(1) + "\"")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.preissteigerung.art").value("PROZENT"))
				.andExpect(jsonPath("$.preissteigerung.prozent").value("10.00"))
				.andExpect(jsonPath("$.preissteigerung.rhythmus").value("JAEHRLICH"))
				.andExpect(jsonPath("$.preisgarantieBis").value(heute.plusMonths(1).toString()))
				.andExpect(jsonPath("$.erinnerungSonderkuendigung").value(true))
				.andExpect(jsonPath("$.berechnet.prognose", hasSize(3)))
				.andExpect(jsonPath("$.berechnet.prognose[0].ab").value(heute.plusMonths(2).toString()))
				.andExpect(jsonPath("$.berechnet.prognose[0].betrag").value("11.00"))
				.andExpect(jsonPath("$.berechnet.prognose[1].betrag").value("12.10"))
				.andExpect(jsonPath("$.berechnet.naechstePreisaenderung.art").value("PROGNOSE"))
				.andExpect(jsonPath("$.berechnet.preisverlauf[0].art").value("GEZAHLT"))
				.andExpect(jsonPath("$.berechnet.preisverlauf[1].art").value("PROGNOSE"))
				.andExpect(jsonPath("$.berechnet.preisverlauf", hasSize(4)))
				.andExpect(jsonPath("$.berechnet.preiszeilen", hasSize(1)))
				.andExpect(jsonPath("$.berechnet.preiszeilen[0].ab").value(seitEinemJahr()))
				.andExpect(jsonPath("$.berechnet.preiszeilen[0].betrag").value("10.00"))
				.andExpect(jsonPath("$.berechnet.preiszeilen[0].art").value("AKTUELL"))
				.andExpect(jsonPath("$.berechnet.preiszeilen[0].automatisch").value(false))
				.andExpect(jsonPath("$.berechnet.preiszeilen[0].errechnet").value(false))
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(get("/api/vertraege/{id}", JsonPath.<String>read(angelegt, "$.id")).with(haushalt.anmeldung()))
				.andExpect(content().json(angelegt, JsonCompareMode.STRICT));
	}

	@Test
	void prueftPreissteigerung() throws Exception {
		String falscherWert = """
				{"art": "PROZENT", "prozent": null, "betrag": "1.00", "rhythmus": null,
				 "naechsteAm": null}""";
		// Erst die Feldregeln, mit gültigen Feldern dann die Regeln über mehrere Felder.
		mockMvc.perform(anlegen(mitSteigerung(abo("10.00", null, null, 0), falscherWert)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'preissteigerung.rhythmus')].code").value("NotNull"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preissteigerung.naechsteAm')].code").value("NotNull"))
				.andExpect(jsonPath("$.felder", hasSize(2)));
		mockMvc.perform(anlegen(mitSteigerung(abo("10.00", null, null, 0), falscherWert
						.replace("\"rhythmus\": null", "\"rhythmus\": \"JAEHRLICH\"")
						.replace("\"naechsteAm\": null", "\"naechsteAm\": \"2027-01-01\""))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'preissteigerung.prozent')].code").value("PassenderWert"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preissteigerung.betrag')].code").value("PassenderWert"))
				.andExpect(jsonPath("$.felder", hasSize(2)));

		for (var fall : new String[][] {{"0", "DecimalMin"}, {"100.01", "DecimalMax"}, {"2.555", "Digits"}}) {
			mockMvc.perform(anlegen(mitSteigerung(abo("10.00", null, null, 0), """
							{"art": "PROZENT", "prozent": "%s", "rhythmus": "JAEHRLICH", "naechsteAm": "2027-01-01"}"""
							.formatted(fall[0]))))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.felder[0].feld").value("preissteigerung.prozent"))
					.andExpect(jsonPath("$.felder[0].code").value(fall[1]));
		}

		for (var fall : new String[][] {{"0.00", "Positive"}, {"1.001", "Digits"}}) {
			mockMvc.perform(anlegen(mitSteigerung(abo("10.00", null, null, 0), """
							{"art": "BETRAG", "betrag": "%s", "rhythmus": "JAEHRLICH", "naechsteAm": "2027-01-01"}"""
							.formatted(fall[0]))))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.felder[0].feld").value("preissteigerung.betrag"))
					.andExpect(jsonPath("$.felder[0].code").value(fall[1]))
					.andExpect(jsonPath("$.felder", hasSize(1)));
		}
	}

	/** Die Angaben des Abos aus {@link #abo} als Änderung: {@code version} und andere Werte. */
	private String aenderung(Object version, String betrag) {
		return abo(betrag, null, null, 0).replaceFirst("\\{", "{\"version\": " + version + ", \"unterbrechungIds\": [], ");
	}

	private MockHttpServletRequestBuilder aendern(String id, String body) {
		return put("/api/vertraege/{id}", id).with(csrf()).with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body);
	}

	@Test
	void aendertVertragUndAntwortetMitNeuenAngaben() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");

		String geaendert = mockMvc.perform(aendern(id, aenderung(0, "20.00")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.betrag").value("20.00"))
				.andExpect(jsonPath("$.berechnet.kostenImJahr").value("240.00"))
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(content().json(geaendert, JsonCompareMode.STRICT));
	}

	/**
	 * Die Antwort samt {@code id}, {@code kategorie} und {@code berechnet} zurückzuschicken ist unlesbar: Unbekannte
	 * Felder lehnt das Backend ab (ADR 0038).
	 */
	@Test
	void lehntMitgeschickteFelderDerAntwortAb() throws Exception {
		String angelegt = angelegt();
		String id = JsonPath.read(angelegt, "$.id");
		String zurueck = angelegt.replaceFirst("\\{", "{\"kategorieId\": \"" + versicherung
						+ "\", \"unterbrechungIds\": [], ")
				.replace("\"Streamingdienst\"", "\"Videodienst\"");

		mockMvc.perform(aendern(id, zurueck))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void veralteteVersionKonflikt() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		mockMvc.perform(aendern(id, aenderung(0, "20.00"))).andExpect(status().isOk());

		mockMvc.perform(aendern(id, aenderung(0, "30.00")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	@Test
	void aendernOhneVersionUngueltig() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");

		mockMvc.perform(aendern(id, abo("20.00", null, null, 0).replaceFirst("\\{", "{\"unterbrechungIds\": [], ")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("version"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	/** Pflicht-Test zur Trennung der Haushalte: Einen fremden Vertrag kann niemand ändern. */
	@Test
	void vertragEinesAnderenHaushaltsAendernNichtGefunden() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(put("/api/vertraege/{id}", id).with(csrf()).with(fremder.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(aenderung(0, "1.00")))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.betrag").value("13.99"))
				.andExpect(jsonPath("$.version").value(0));
	}

	@Test
	void unbekanntenVertragAendernNichtGefunden() throws Exception {
		mockMvc.perform(aendern(UUID.randomUUID().toString(), aenderung(0, "20.00")))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	@Test
	void aendernMitIdOhneUuidFormatUngueltig() throws Exception {
		mockMvc.perform(aendern("42", aenderung(0, "20.00")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void aendernOhneGebuchteKomponenteVerboten() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(put("/api/vertraege/{id}", id).with(csrf()).with(ohne.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(aenderung(0, "20.00")))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	private MockHttpServletRequestBuilder loeschen(String id, Object version, TestHaushalt als) {
		var anfrage = delete("/api/vertraege/{id}", id).with(csrf()).with(als.anmeldung());
		return version == null ? anfrage : anfrage.param("version", String.valueOf(version));
	}

	@Test
	void loeschtVertrag() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");

		mockMvc.perform(loeschen(id, 0, haushalt))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));

		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/vertraege").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$", hasSize(0)));
		// Zweites Löschen: schon weg.
		mockMvc.perform(loeschen(id, 0, haushalt))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	@Test
	void loeschenMitVeralteterVersionKonflikt() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		mockMvc.perform(aendern(id, aenderung(0, "20.00"))).andExpect(status().isOk());

		mockMvc.perform(loeschen(id, 0, haushalt))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.betrag").value("20.00"));
	}

	@Test
	void loeschenOhneOderMitUngueltigerVersionUngueltig() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");

		mockMvc.perform(loeschen(id, null, haushalt))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
		mockMvc.perform(loeschen(id, "abc", haushalt))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
	}

	/** Pflicht-Test zur Trennung der Haushalte: Einen fremden Vertrag kann niemand löschen. */
	@Test
	void vertragEinesAnderenHaushaltsLoeschenNichtGefunden() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(loeschen(id, 0, fremder))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
	}

	@Test
	void unbekanntenVertragLoeschenNichtGefunden() throws Exception {
		mockMvc.perform(loeschen(UUID.randomUUID().toString(), 0, haushalt))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	@Test
	void loeschenMitIdOhneUuidFormatUngueltig() throws Exception {
		mockMvc.perform(loeschen("42", 0, haushalt))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void loeschenOhneGebuchteKomponenteVerboten() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(loeschen(id, 0, ohne))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
	}

	@Test
	void prueftFelder() throws Exception {
		// Mit ungültigen Feldern nur die Feldregeln: Die Regeln über mehrere Felder prüft erst der Vertrag.
		mockMvc.perform(anlegen(abo("0.00", "2026-05-01", "2026-04-30", 25)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[0].betrag')].code").value("Positive"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'kuendigungsfristMonate')].code").value("Max"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'kuendigungsfristMonate')].parameter.value").value(24))
				.andExpect(jsonPath("$.felder", hasSize(2)));
		mockMvc.perform(anlegen(abo("10.00", "2026-05-01", "2026-04-30", 1)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("laufzeitende"))
				.andExpect(jsonPath("$.felder[0].code").value("LaufzeitendeNachBeginn"))
				.andExpect(jsonPath("$.felder[0].parameter.beginn").value("2026-05-01"))
				.andExpect(jsonPath("$.felder", hasSize(1)));
	}

	/** {@code abo} in der Währung {@code waehrung}. */
	private static String inWaehrung(String abo, String waehrung) {
		return abo.replace("\"waehrung\": \"EUR\"", "\"waehrung\": \"" + waehrung + "\"");
	}

	/**
	 * Kein Betrag hat mehr Nachkommastellen als die Währung des Vertrags: ISK hat keine. Geprüft an Preisen,
	 * Einmalkosten und dem Betrag der Preissteigerung, mit den Positionen in der Anfrage.
	 */
	@Test
	void prueftNachkommastellenDerWaehrung() throws Exception {
		String mitEinmalkosten = mitEinmalkosten(inWaehrung(abo("1250.50", null, null, 0), "ISK"),
				einmalkosten("Gebühr", "100", "2026-01-01") + ", " + einmalkosten("Gerät", "99.90", "2025-01-01"));
		mockMvc.perform(anlegen(mitSteigerung(mitEinmalkosten, """
						{"art": "BETRAG", "betrag": "10.5", "rhythmus": "JAEHRLICH", "naechsteAm": "2027-01-01"}""")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[*].feld", containsInAnyOrder("preise[0].betrag", "einmalkosten[1].betrag",
						"preissteigerung.betrag")))
				.andExpect(jsonPath("$.felder[*].code", containsInAnyOrder("Nachkommastellen", "Nachkommastellen",
						"Nachkommastellen")))
				.andExpect(jsonPath("$.felder[0].parameter.stellen").value(0));

		mockMvc.perform(anlegen(inWaehrung(abo("1250", null, null, 0), "ISK")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.waehrung").value("ISK"))
				.andExpect(jsonPath("$.betrag").value("1250"));
	}

	/**
	 * Wechselt der Vertrag die Währung, passen sich seine Beträge an deren Nachkommastellen an (gerundet, nicht
	 * umgerechnet); ohne Wechsel werden zu viele Stellen abgelehnt.
	 */
	@Test
	void waehrungswechselPasstBetraegeAn() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");

		mockMvc.perform(aendern(id, inWaehrung(aenderung(0, "13.99"), "ISK")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.waehrung").value("ISK"))
				.andExpect(jsonPath("$.betrag").value("14"))
				.andExpect(jsonPath("$.preise[0].betrag").value("14"));
		mockMvc.perform(aendern(id, inWaehrung(aenderung(1, "13.99"), "ISK")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("preise[0].betrag"))
				.andExpect(jsonPath("$.felder[0].code").value("Nachkommastellen"));
	}

	/**
	 * Ändert der Haushalt seine Währung, behalten die Verträge ihre (#224); die Übersicht rechnet sie in die neue um
	 * ({@code FesteKurse}: 1 EUR = 1,10 USD an jedem Werktag).
	 */
	@Test
	void haushaltswaehrungAendernRechnetDieUebersichtUm() throws Exception {
		String id = JsonPath.read(angelegt(), "$.id");

		mockMvc.perform(put("/api/haushalt/waehrung").with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"waehrung\": \"USD\", \"version\": 0}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.waehrung").value("USD"))
				.andExpect(jsonPath("$.version").value(1));

		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.waehrung").value("EUR"))
				.andExpect(jsonPath("$.betrag").value("13.99"))
				.andExpect(jsonPath("$.version").value(0));
		// 13,99 × 1,10 = 15,389; im Jahr 167,88 × 1,10 = 184,668.
		mockMvc.perform(get("/api/vertraege/uebersicht").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kostenProMonat.wert").value("15.39"))
				.andExpect(jsonPath("$.kostenProMonat.waehrung").value("USD"))
				.andExpect(jsonPath("$.kostenImJahr.wert").value("184.67"))
				.andExpect(jsonPath("$.einmalkostenImJahr.waehrung").value("USD"))
				.andExpect(jsonPath("$.umgerechnet").value(true))
				.andExpect(jsonPath("$.unvollstaendig").value(false))
				.andExpect(jsonPath("$.kursVom").isNotEmpty());
	}

	/** Die Währung steht einmal am Vertrag; eine unbekannte ist ein Feldfehler, kein {@code ANFRAGE_UNGUELTIG}. */
	@Test
	void prueftWaehrung() throws Exception {
		for (String waehrung : new String[] {"\"XAU\"", "\"XYZ\""}) {
			mockMvc.perform(anlegen(abo("10.00", null, null, 0).replace("\"waehrung\": \"EUR\"", "\"waehrung\": " + waehrung)))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
					.andExpect(jsonPath("$.felder[0].feld").value("waehrung"))
					.andExpect(jsonPath("$.felder[0].code").value("ErlaubteWaehrung"))
					.andExpect(jsonPath("$.felder[0].parameter.waehrungen[0]").value("EUR"))
					.andExpect(jsonPath("$.felder", hasSize(1)));
		}
		mockMvc.perform(anlegen(abo("10.00", null, null, 0).replace("\"waehrung\": \"EUR\"", "\"waehrung\": null")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("waehrung"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	/**
	 * Die Regeln der Preisliste; die Fehler hängen an der Zeile in der Reihenfolge der Anfrage, obwohl der Vertrag sie
	 * sortiert prüft. Bei einer Wiederholung ist die spätere in der Anfrage der Fehler.
	 */
	@Test
	void prueftPreise() throws Exception {
		mockMvc.perform(anlegen(abo("10.00", "2020-01-01", null, 0).replaceFirst("\"preise\": \\[.*?\\],", """
						"preise": [{"gueltigAb": null, "betrag": "10.00"},
						           {"gueltigAb": "2019-01-01", "betrag": "14.001"}],""")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[0].gueltigAb')].code").value("NotNull"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[1].betrag')].code").value("Digits"))
				.andExpect(jsonPath("$.felder", hasSize(2)));

		String preise = """
				"preise": [{"gueltigAb": "2026-01-01", "betrag": "12.00"},
				           {"gueltigAb": "2020-01-01", "betrag": "10.00"},
				           {"gueltigAb": "2026-01-01", "betrag": "13.00"},
				           {"gueltigAb": "2019-01-01", "betrag": "14.00"}],""";

		mockMvc.perform(anlegen(abo("10.00", "2020-01-01", null, 0).replaceFirst("\"preise\": \\[.*?\\],", preise)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[2].gueltigAb')].code").value("GueltigAbEindeutig"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[3].gueltigAb')].code").value("PreisNichtVorBeginn"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[3].gueltigAb')].parameter.beginn").value("2020-01-01"))
				.andExpect(jsonPath("$.felder", hasSize(2)));
	}

	/** Der früheste Preis gilt genau ab Beginn, nicht später; der Fehler hängt an ihm, auch wenn er nicht vorne steht. */
	@Test
	void fruehesterPreisAbBeginn() throws Exception {
		String preise = """
				"preise": [{"gueltigAb": "2021-01-01", "betrag": "11.00"},
				           {"gueltigAb": "2020-03-01", "betrag": "10.00"}],""";

		mockMvc.perform(anlegen(abo("10.00", "2020-01-01", null, 0).replaceFirst("\"preise\": \\[.*?\\],", preise)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("preise[1].gueltigAb"))
				.andExpect(jsonPath("$.felder[0].code").value("ErsterPreisAbBeginn"))
				.andExpect(jsonPath("$.felder", hasSize(1)));
	}

	@Test
	void preiseNichtLeerUndBegrenzt() throws Exception {
		String preis = "{\"gueltigAb\": \"" + seitEinemJahr() + "\", \"betrag\": \"10.00\"}";

		mockMvc.perform(anlegen(abo("10.00", null, null, 0).replaceFirst("\"preise\": \\[.*?\\],", "\"preise\": [],")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("preise"))
				.andExpect(jsonPath("$.felder[0].code").value("NotEmpty"));
		// Ein Eintrag zu viel; dass alle dasselbe Datum haben, meldet zusätzlich GueltigAbEindeutig.
		mockMvc.perform(anlegen(abo("10.00", null, null, 0).replaceFirst("\"preise\": \\[.*?\\],",
						"\"preise\": [" + String.join(",", Collections.nCopies(Preisangabe.HOECHSTENS + 1, preis)) + "],")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise')].code").value("Size"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise')].parameter.max").value(Preisangabe.HOECHSTENS));
	}

	/**
	 * Ohne Grenze gäbe es einen Überlauf beim Weiterzählen bzw. Postgres könnte nicht speichern: 500 statt 400. Mehr
	 * als vier Stellen im Jahr sind schon kein {@code Datum}.
	 */
	@Test
	void extremeDatenUngueltig() throws Exception {
		mockMvc.perform(anlegen(abo("13.99", "1899-12-31", "+6000000-01-01", 1)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[*].feld")
						.value(containsInAnyOrder("beginn", "laufzeitende", "preise[0].gueltigAb")))
				.andExpect(jsonPath("$.felder[*].code")
						.value(containsInAnyOrder("PlausiblesDatum", "Datum", "PlausiblesDatum")));

		String id = JsonPath.read(angelegt(), "$.id");
		mockMvc.perform(aendern(id, aenderung(0, "20.00").replace("\"gekuendigtZum\": null",
						"\"gekuendigtZum\": \"2200-01-01\"")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("gekuendigtZum"))
				.andExpect(jsonPath("$.felder[0].code").value("PlausiblesDatum"));

		mockMvc.perform(vorschau("""
						{"kuendbar": true, "beginn": "9999-12-31", "verlaengerung": "ZWOELF_MONATE"}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("beginn"))
				.andExpect(jsonPath("$.felder[0].code").value("PlausiblesDatum"));
	}

	private MockHttpServletRequestBuilder vorschau(String body) {
		return post("/api/vertraege/vorschau").with(csrf()).with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body);
	}

	@Test
	void vorschauBerechnetWieGespeichertOhneZuSpeichern() throws Exception {
		String vertrag = mitAnteil(abo("13.99", null, heute.plusDays(100).toString(), 1), "50");
		String angelegt = mockMvc.perform(anlegen(vertrag))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		// Dieselben Werte ergeben dieselben Ergebnisse; die Felder, die nur gespeichert werden, kennt die Vorschau nicht.
		var formular = JsonPath.parse(vertrag);
		for (String feld : new String[] {"anbieter", "bezeichnung", "kategorieId", "vertragsnummer", "zahlungsweg",
				"erinnerungSonderkuendigung", "notiz"}) {
			formular.delete("$." + feld);
		}
		String vorschau = mockMvc.perform(vorschau(formular.jsonString()))
				.andExpect(status().isOk())
				.andExpect(header().doesNotExist("Location"))
				.andExpect(jsonPath("$.eigenerAnteil.betrag").value("7.00"))
				.andExpect(jsonPath("$.eigenerAnteil.kostenProMonat").value("7.00"))
				.andExpect(jsonPath("$.prognose", hasSize(0)))
				.andExpect(jsonPath("$.einmalkosten").doesNotExist())
				.andExpect(jsonPath("$.preise", hasSize(1)))
				.andExpect(jsonPath("$.preise[0].neu").value(false))
				.andExpect(jsonPath("$.vorschlagNaechsteAm").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		for (var paar : new String[][] {{"$.betrag", "$.betrag"}, {"$.preise[0].gueltigAb", "$.preise[0].gueltigAb"},
				{"$.preise[0].betrag", "$.preise[0].betrag"}, {"$.preise[0].art", "$.preise[0].art"},
				{"$.preise[0].automatisch", "$.preise[0].automatisch"},
				{"$.kostenProMonat", "$.berechnet.kostenProMonat"},
				{"$.naechstePreisaenderung", "$.berechnet.naechstePreisaenderung"},
				{"$.kuendigung", "$.berechnet.kuendigung"}}) {
			assertThat(JsonPath.<Object>read(vorschau, paar[0])).as(paar[0])
					.isEqualTo(JsonPath.read(angelegt, paar[1]));
		}
		assertThat(jdbc.sql("SELECT count(*) FROM vertrag WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(Long.class)
				.single()).isEqualTo(1);
	}

	@Test
	void pflichtfelder() throws Exception {
		mockMvc.perform(anlegen("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[*].feld").value(containsInAnyOrder(
						"anbieter", "kategorieId", "waehrung", "preise", "zahlweise", "beginn", "einmalkosten",
						"erinnerungSonderkuendigung", "kuendbar")));
	}

	@Test
	void unbekannteKategorie() throws Exception {
		mockMvc.perform(anlegen(abo("13.99", null, null, 0).replace(versicherung.toString(),
						UUID.randomUUID().toString())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("kategorieId"))
				.andExpect(jsonPath("$.felder[0].code").value("Unbekannt"));
	}

	@Test
	void ohneGebuchteKomponenteVerboten() throws Exception {
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);
		mockMvc.perform(post("/api/vertraege").with(csrf()).with(ohne.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(abo("13.99", null, null, 0)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	/** {@link #abo} seit einem Jahr, gekündigt zum Tag vor einem Monat. */
	private String beendetesAbo() throws Exception {
		return mockMvc.perform(anlegen(abo("13.99", null, null, 0).replace("\"gekuendigtZum\": null",
						"\"gekuendigtZum\": " + json(heute.minusMonths(1).toString()))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.berechnet.status").value("BEENDET"))
				.andExpect(jsonPath("$.berechnet.wiederaufnahme.fruehestens").value(heute.minusMonths(1).plusDays(1).toString()))
				.andExpect(jsonPath("$.berechnet.wiederaufnahme.vorschlag").value(heute.toString()))
				.andExpect(jsonPath("$.unterbrechungen", hasSize(0)))
				.andReturn().getResponse().getContentAsString();
	}

	private MockHttpServletRequestBuilder wiederaufnehmen(String id, String body) {
		return post("/api/vertraege/{id}/wiederaufnahme", id).with(csrf()).with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body);
	}

	private static String wiederaufnahme(Object version, String datum, String betrag) {
		return """
				{"version": %s, "datum": %s, "laufzeitende": null, "verlaengerung": "ZAHLUNGSINTERVALL",
				 "kuendigungsfristMonate": 0, "betrag": %s}
				""".formatted(version, json(datum), json(betrag));
	}

	@Test
	void nimmtVertragWiederAuf() throws Exception {
		String id = JsonPath.read(beendetesAbo(), "$.id");

		String antwort = mockMvc.perform(wiederaufnehmen(id, wiederaufnahme(0, heute.toString(), "14.99")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.gekuendigtZum").doesNotExist())
				.andExpect(jsonPath("$.betrag").value("14.99"))
				.andExpect(jsonPath("$.unterbrechungen", hasSize(1)))
				.andExpect(jsonPath("$.unterbrechungen[0].von").value(heute.minusMonths(1).plusDays(1).toString()))
				.andExpect(jsonPath("$.unterbrechungen[0].bis").value(heute.minusDays(1).toString()))
				.andExpect(jsonPath("$.unterbrechungen[0].art").value("KUENDIGUNG"))
				.andExpect(jsonPath("$.berechnet.status").value("AKTIV"))
				.andExpect(jsonPath("$.berechnet.aktuellerBeginn").value(heute.toString()))
				.andExpect(jsonPath("$.berechnet.wiederaufnahme").doesNotExist())
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(content().json(antwort, JsonCompareMode.STRICT));
	}

	@Test
	void wiederaufnahmeFehler() throws Exception {
		String id = JsonPath.read(beendetesAbo(), "$.id");

		mockMvc.perform(wiederaufnehmen(id, wiederaufnahme(0, heute.minusMonths(1).toString(), null)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("datum"))
				.andExpect(jsonPath("$.felder[0].code").value("NachVertragsende"))
				.andExpect(jsonPath("$.felder[0].parameter.vertragsende").value(heute.minusMonths(1).toString()));
		mockMvc.perform(wiederaufnehmen(id, "{\"datum\": null}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[*].feld").value(containsInAnyOrder("version", "datum")));
		mockMvc.perform(wiederaufnehmen(id, wiederaufnahme(5, heute.toString(), null)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
		mockMvc.perform(wiederaufnehmen(id, wiederaufnahme(0, heute.toString(), null))).andExpect(status().isOk());
		// Jetzt läuft er wieder.
		mockMvc.perform(wiederaufnehmen(id, wiederaufnahme(1, heute.plusDays(1).toString(), null)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("WIEDERAUFNAHME_NICHT_MOEGLICH"));
	}

	/** Pflicht-Test zur Trennung der Haushalte: Einen fremden Vertrag kann niemand wieder aufnehmen. */
	@Test
	void vertragEinesAnderenHaushaltsWiederaufnehmenNichtGefunden() throws Exception {
		String id = JsonPath.read(beendetesAbo(), "$.id");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(post("/api/vertraege/{id}/wiederaufnahme", id).with(csrf()).with(fremder.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(wiederaufnahme(0, heute.toString(), null)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		mockMvc.perform(get("/api/vertraege/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.berechnet.status").value("BEENDET"))
				.andExpect(jsonPath("$.version").value(0));
	}

	@Test
	void unterbrechungUeberPutEntfernen() throws Exception {
		String id = JsonPath.read(beendetesAbo(), "$.id");
		mockMvc.perform(wiederaufnehmen(id, wiederaufnahme(0, heute.toString(), null))).andExpect(status().isOk());

		mockMvc.perform(aendern(id, aenderung(1, "13.99").replace("\"unterbrechungIds\": []",
						"\"unterbrechungIds\": [\"" + UUID.randomUUID() + "\"]")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("unterbrechungIds[0]"))
				.andExpect(jsonPath("$.felder[0].code").value("Unbekannt"));
		mockMvc.perform(aendern(id, aenderung(1, "13.99")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unterbrechungen", hasSize(0)))
				.andExpect(jsonPath("$.berechnet.aktuellerBeginn").value(seitEinemJahr()));
	}

}
