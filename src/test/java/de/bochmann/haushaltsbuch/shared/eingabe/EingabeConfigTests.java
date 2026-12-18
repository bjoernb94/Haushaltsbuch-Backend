package de.bochmann.haushaltsbuch.shared.eingabe;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Was die API in Request-Bodys annimmt ({@code docs/api.md} „Was die API annimmt“): je Regel eine Ablehnung, über die
 * Vorschau der Verträge, weil sie Felder jeden Typs hat und außer {@code kuendbar} keine Pflichtfelder. Die
 * Einstellungen gelten für alle Endpunkte ({@link EingabeConfig#strengesLesen}, {@code shared.zeit.Datum}).
 */
@IntegrationTest
class EingabeConfigTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private HaushaltService haushaltService;

	private TestHaushalt haushalt;

	@BeforeEach
	void haushalt() {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
	}

	private ResultActions vorschau(String body) throws Exception {
		return mockMvc.perform(post("/api/vertraege/vorschau").with(csrf()).with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	/** Die Vorschau mit {@code kuendbar} und den {@code felder}n. */
	private ResultActions mit(String felder) throws Exception {
		return vorschau("{\"kuendbar\": true, " + felder + "}");
	}

	private void unlesbar(ResultActions antwort) throws Exception {
		antwort.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	/** Allein mit dem Feldfehler {@code code} an {@code beginn}. */
	private void feldfehler(ResultActions antwort, String code) throws Exception {
		antwort.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("beginn"))
				.andExpect(jsonPath("$.felder[0].code").value(code));
	}

	@Test
	void gueltigeWerte() throws Exception {
		mit("""
				"zahlweise": "MONATLICH", "kuendigungsfristMonate": 1, "beginn": "2026-12-17",
				"preise": [{"gueltigAb": "2026-12-17", "betrag": "1.00"}]
				""").andExpect(status().isOk());
	}

	@Test
	void unbekanntesFeld() throws Exception {
		unlesbar(mit("\"zahlwiese\": \"MONATLICH\""));
	}

	@Test
	void ganzzahlAlsString() throws Exception {
		unlesbar(mit("\"kuendigungsfristMonate\": \"1\""));
	}

	@Test
	void kommazahlFuerGanzzahl() throws Exception {
		unlesbar(mit("\"kuendigungsfristMonate\": 1.0"));
	}

	@Test
	void leererStringFuerGanzzahl() throws Exception {
		unlesbar(mit("\"kuendigungsfristMonate\": \"\""));
	}

	@Test
	void wahrheitswertAlsZahl() throws Exception {
		unlesbar(vorschau("{\"kuendbar\": 1}"));
	}

	@Test
	void wahrheitswertAlsString() throws Exception {
		unlesbar(vorschau("{\"kuendbar\": \"true\"}"));
	}

	@Test
	void leererStringFuerWahrheitswert() throws Exception {
		unlesbar(vorschau("{\"kuendbar\": \"\"}"));
	}

	@Test
	void unbekannterEnumWert() throws Exception {
		unlesbar(mit("\"zahlweise\": \"WOECHENTLICH\""));
	}

	@Test
	void enumInAndererSchreibweise() throws Exception {
		unlesbar(mit("\"zahlweise\": \"monatlich\""));
	}

	@Test
	void enumAlsZahl() throws Exception {
		unlesbar(mit("\"zahlweise\": 0"));
	}

	@Test
	void leererStringFuerEnum() throws Exception {
		unlesbar(mit("\"zahlweise\": \"\""));
	}

	@Test
	void einzelwertStattListe() throws Exception {
		unlesbar(mit("\"preise\": {\"gueltigAb\": \"2025-01-01\", \"betrag\": \"1.00\"}"));
	}

	@Test
	void leererStringFuerListe() throws Exception {
		unlesbar(mit("\"preise\": \"\""));
	}

	@Test
	void leererStringFuerObjekt() throws Exception {
		unlesbar(mit("\"preissteigerung\": \"\""));
	}

	/** Kein Feld einer Anfrage ist primitiv; gilt trotzdem, damit ein künftiges nicht still 0 oder false wird. */
	@Test
	void nullFuerPrimitivesFeld() {
		record MitPrimitiv(int anzahl) {
		}
		assertThatThrownBy(() -> jsonMapper.readValue("{\"anzahl\": null}", MitPrimitiv.class))
				.isInstanceOf(MismatchedInputException.class);
	}

	@Test
	void datumAlsZahl() throws Exception {
		unlesbar(mit("\"beginn\": 20261217"));
	}

	@Test
	void datumAlsListe() throws Exception {
		unlesbar(mit("\"beginn\": [2026, 12, 17]"));
	}

	@Test
	void datumInDeutscherForm() throws Exception {
		feldfehler(mit("\"beginn\": \"17.12.2026\""), "Datum");
	}

	@Test
	void datumMitUhrzeit() throws Exception {
		feldfehler(mit("\"beginn\": \"2026-12-17T00:00:00Z\""), "Datum");
	}

	@Test
	void datumOhneTrennzeichen() throws Exception {
		feldfehler(mit("\"beginn\": \"20261217\""), "Datum");
	}

	@Test
	void datumOhneFuehrendeNullen() throws Exception {
		feldfehler(mit("\"beginn\": \"2026-1-7\""), "Datum");
	}

	@Test
	void datumDasEsNichtGibt() throws Exception {
		feldfehler(mit("\"beginn\": \"2026-02-30\""), "Datum");
	}

	/** Ein Datum ist kein Text: nicht bereinigt, Leerraum ist ein Verstoß. */
	@Test
	void datumMitLeerraum() throws Exception {
		feldfehler(mit("\"beginn\": \" 2026-12-17\""), "Datum");
	}

	/** Anders als ein Text nicht {@code null}. */
	@Test
	void leererStringFuerDatum() throws Exception {
		feldfehler(mit("\"beginn\": \"\""), "Datum");
	}

	/** Ein Dezimalwert ist kein Text: nicht bereinigt, Leerraum ist ein Verstoß. */
	@Test
	void dezimalwertMitLeerraum() throws Exception {
		mit("\"anteilProzent\": \" 50\"").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("anteilProzent"))
				.andExpect(jsonPath("$.felder[0].code").value("Dezimalzahl"))
				.andExpect(jsonPath("$.felder", hasSize(1)));
	}

	/** Anders als ein Text nicht {@code null}. */
	@Test
	void leererStringFuerDezimalwert() throws Exception {
		mit("\"anteilProzent\": \"\"").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("anteilProzent"))
				.andExpect(jsonPath("$.felder[0].code").value("Dezimalzahl"))
				.andExpect(jsonPath("$.felder", hasSize(1)));
	}

	@Test
	void dezimalwertAlsZahl() throws Exception {
		unlesbar(mit("\"anteilProzent\": 50"));
	}

	/** Das Muster steht als Parameter wie in der OpenAPI; die Grenzen prüft erst ein gültiges Datum. */
	@Test
	void datumMitMusterUndNurEinemFehler() throws Exception {
		mit("\"beginn\": \"31.12.1899\"")
				.andExpect(jsonPath("$.felder[0].parameter.muster").value(Datumswerte.MUSTER))
				.andExpect(jsonPath("$.felder", hasSize(1)));
		feldfehler(mit("\"beginn\": \"1899-12-31\""), "PlausiblesDatum");
	}

	/** Mit den übrigen Feldfehlern in einer Antwort, an der Stelle in der Liste. */
	@Test
	void datumInListeMitAnderenFeldfehlern() throws Exception {
		mit("\"preise\": [{\"gueltigAb\": \"17.12.2026\", \"betrag\": \"1,00\"}]")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[0].gueltigAb')].code").value("Datum"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'preise[0].betrag')].code").value("Dezimalzahl"))
				.andExpect(jsonPath("$.felder", hasSize(2)));
	}

}
