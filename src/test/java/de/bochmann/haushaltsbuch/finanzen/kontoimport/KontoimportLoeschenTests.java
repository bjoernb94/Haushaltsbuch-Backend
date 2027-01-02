package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen.Testlesen;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO_IBAN;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.datei;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.giroDezember;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.giroMit;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.giroOhneSaldo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Übernommene Importe auflisten und löschen (IL-1 bis IL-7), mit echten Dateien der ING. Fertig, wenn: Import
 * übernehmen und wieder löschen ergibt den Stand davor, auch mit zusammengeführten Buchungen und Überschneidungen.
 */
@IntegrationTest
class KontoimportLoeschenTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private ApplicationContext kontext;

	private TestHaushalt haushalt;

	private String konto;

	@BeforeEach
	void kontoAnlegen() throws Exception {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		konto = JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf())
						.with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"bankSchluessel": "ING", "bankName": null, "name": "Haushaltskonto",
								 "kontotyp": "GIROKONTO", "waehrung": "EUR", "iban": "%s", "zinssatz": null}
								""".formatted(GIRO_IBAN)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	/** Legt einen Import mit den Dateien an und liest sie; danach wartet er auf die Prüfung. */
	private String gelesen(Map<String, byte[]> dateien) throws Exception {
		String id = JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten/{id}/importe", konto).with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
		for (Map.Entry<String, byte[]> datei : dateien.entrySet()) {
			mockMvc.perform(multipart("/api/finanzen/importe/{id}/dateien", id)
							.file(new MockMultipartFile("datei", datei.getKey(), "text/csv", datei.getValue()))
							.with(csrf()).with(haushalt.anmeldung()))
					.andExpect(status().isCreated());
		}
		mockMvc.perform(post("/api/finanzen/importe/{id}/lesen", id).with(csrf()).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
		Testlesen.allesLesen(kontext);
		return id;
	}

	/** @param entscheidungen die Felder nach {@code buchungsstand}, mit führendem Komma, oder leer */
	private ResultActions uebernehmen(String importId, String entscheidungen) throws Exception {
		return mockMvc.perform(post("/api/finanzen/importe/{id}/uebernahme", importId).with(csrf())
				.with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"buchungsstand\": %d%s}".formatted(buchungsstand(), entscheidungen)));
	}

	/** Liest die Datei und übernimmt sie mit den voreingestellten Entscheidungen. */
	private String uebernommen(String name, byte[] inhalt) throws Exception {
		String id = gelesen(Map.of(name, inhalt));
		uebernehmen(id, "").andExpect(status().isOk());
		return id;
	}

	private ResultActions loeschen(TestHaushalt als, String importId) throws Exception {
		return mockMvc.perform(delete("/api/finanzen/importe/{id}", importId).with(csrf()).with(als.anmeldung()));
	}

	private ResultActions loeschvorschau(TestHaushalt als, String importId) throws Exception {
		return mockMvc.perform(get("/api/finanzen/importe/{id}/loeschvorschau", importId).with(als.anmeldung()));
	}

	private ResultActions auflisten(TestHaushalt als) throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{id}/importe", konto).with(als.anmeldung()));
	}

	private ResultActions kontoAbrufen() throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{id}", konto).with(haushalt.anmeldung()));
	}

	/**
	 * Das Konto und seine Buchungen, wie die SPA sie sieht, ohne Versionen und Buchungsstand: Die ändern sich mit
	 * jeder Änderung, auch wenn danach alles wieder so ist wie vorher.
	 */
	private String kontostand() throws Exception {
		String kontoJson = kontoAbrufen().andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		StringBuilder zustand = new StringBuilder(ohneVersion(kontoJson));
		String laufender = buchungen(null);
		zustand.append('\n').append(ohneVersion(laufender));
		// Jeder Monat mit Buchungen kommt einzeln (ADR 0056).
		for (String monat : JsonPath.<List<String>>read(laufender, "$.monateMitBuchungen")) {
			zustand.append('\n').append(ohneVersion(buchungen(monat)));
		}
		return zustand.toString();
	}

	private String buchungen(@Nullable String monat) throws Exception {
		var anfrage = get("/api/finanzen/bankkonten/{id}/buchungen", konto).with(haushalt.anmeldung());
		if (monat != null) {
			anfrage.param("monat", monat);
		}
		return mockMvc.perform(anfrage).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private static String ohneVersion(String json) {
		return JsonPath.using(Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS)).parse(json)
				.delete("$..version").delete("$..buchungsstand").jsonString();
	}

	private String buchungVonHand(String betrag, String datum, String name, String verwendungszweck,
			String kontostandDavor) throws Exception {
		return JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten/{id}/buchungen", konto)
						.with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"richtung": "AUSGABE", "betrag": "%s", "datum": "%s", "name": "%s",
								 "verwendungszweck": %s, "kontostandDavor": %s}
								""".formatted(betrag, datum, name, verwendungszweck == null ? "null"
								: "\"" + verwendungszweck + "\"", kontostandDavor == null ? "null"
								: "\"" + kontostandDavor + "\"")))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private long buchungsstand() {
		return jdbc.sql("SELECT buchungsstand FROM bankkonto WHERE id = ?").param(UUID.fromString(konto))
				.query(Long.class).single();
	}

	private long anzahl(String tabelle) {
		return jdbc.sql("SELECT count(*) FROM " + tabelle + " WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(Long.class).single();
	}

	/**
	 * Fertig, wenn; IL-4, KS-12: Eine Buchung von Hand wird beim Import zusammengeführt, eine andere bleibt neben dem
	 * Auszug stehen, und der Kontostand vor der ersten Buchung zählt nach der Übernahme nicht mehr. Nach dem Löschen
	 * ist alles wie vorher: Die zusammengeführte hat Tag, Name und Verwendungszweck von Hand zurück, auch nachdem ihr
	 * eigener Name geleert war (BU-4), und der Kontostand vor der ersten Buchung gilt wieder.
	 */
	@Test
	void uebernehmenUndLoeschenErgibtDenStandDavor() throws Exception {
		String strom = buchungVonHand("85.00", "2026-11-03", "Strom", "Abschlag", "250.00");
		buchungVonHand("3.33", "2026-11-15", "Kiosk", null, null);
		String vorher = kontostand();
		String importId = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		long version = jdbc.sql("SELECT version FROM buchung WHERE id = ?").param(UUID.fromString(strom))
				.query(Long.class).single();
		mockMvc.perform(put("/api/finanzen/bankkonten/{id}/buchungen/{buchungId}", konto, strom).with(csrf())
						.with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"version": %d, "richtung": "AUSGABE", "betrag": "85.00", "datum": "2026-11-02",
								 "name": null, "verwendungszweck": "Abschlag Strom Vertrag 4711"}
								""".formatted(version)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Stadtwerke Musterstadt GmbH"))
				.andExpect(jsonPath("$.buchungstext").value("Lastschrift"));
		long stand = buchungsstand();

		loeschen(haushalt, importId).andExpect(status().isNoContent());

		assertThat(kontostand()).isEqualTo(vorher);
		assertThat(jdbc.sql("SELECT * FROM buchung WHERE id = ?").param(UUID.fromString(strom)).query().singleRow())
				.containsEntry("herkunft", "VON_HAND")
				.containsEntry("name", "Strom")
				.containsEntry("name_laut_bank", null)
				.containsEntry("verwendungszweck", "Abschlag")
				.containsEntry("urspruengliches_datum", null)
				.containsEntry("urspruenglicher_verwendungszweck", null)
				.containsEntry("urspruenglicher_name", null)
				.containsEntry("buchungstext", null)
				.containsEntry("referenz", null);
		assertThat(anzahl("buchung")).isEqualTo(2);
		assertThat(anzahl("kontoimport")).isZero();
		assertThat(anzahl("kontoimport_datei")).isZero();
		assertThat(anzahl("kontoauszug")).isZero();
		assertThat(anzahl("bankkonto_saldo")).isOne();
		assertThat(buchungsstand()).isEqualTo(stand + 1);
		auflisten(haushalt).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
	}

	/**
	 * Fertig, wenn; IL-5: Zwei Importe überschneiden sich am 20. und 28.11. Nach dem Löschen des neueren ist das
	 * Konto wie nach dem ersten; die Buchungen aus beiden bleiben.
	 */
	@Test
	void ueberschneidungBleibtImAnderenImport() throws Exception {
		uebernommen("Umsatzanzeige.csv", datei(GIRO));
		String vorher = kontostand();
		String dezember = uebernommen("Umsatzanzeige_Dezember.csv", giroDezember());
		kontoAbrufen().andExpect(jsonPath("$.kontostand.wert").value("1741.36"));

		loeschvorschau(haushalt, dezember)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.geloeschteBuchungen").value(1))
				.andExpect(jsonPath("$.wiederhergestellteBuchungen").value(0))
				.andExpect(jsonPath("$.kontostandVorher.wert").value("1741.36"))
				.andExpect(jsonPath("$.kontostandNachher.wert").value("1791.36"))
				.andExpect(jsonPath("$.kontostandNachher.waehrung").value("EUR"))
				.andExpect(jsonPath("$.einzigerImport").value(false));
		loeschen(haushalt, dezember).andExpect(status().isNoContent());

		assertThat(kontostand()).isEqualTo(vorher);
		assertThat(anzahl("buchung")).isEqualTo(8);
	}

	/**
	 * IL-5, IL-6: Wird der ältere von zwei Importen gelöscht, bleiben die Buchungen, die auch im neueren stehen, und
	 * der Kontostand ändert sich nicht, weil der neueste Saldo bleibt.
	 */
	@Test
	void aeltererImportLaesstDenKontostand() throws Exception {
		String november = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		uebernommen("Umsatzanzeige_Dezember.csv", giroDezember());

		loeschvorschau(haushalt, november)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.geloeschteBuchungen").value(6))
				.andExpect(jsonPath("$.kontostandVorher.wert").value("1741.36"))
				.andExpect(jsonPath("$.kontostandNachher.wert").value("1741.36"))
				.andExpect(jsonPath("$.einzigerImport").value(false));
		loeschen(haushalt, november).andExpect(status().isNoContent());

		assertThat(anzahl("buchung")).isEqualTo(3);
		kontoAbrufen()
				.andExpect(jsonPath("$.kontostand.wert").value("1741.36"))
				.andExpect(jsonPath("$.abgedeckteZeitraeume", hasSize(1)))
				.andExpect(jsonPath("$.abgedeckteZeitraeume[0].von").value("2026-11-20"));
		auflisten(haushalt).andExpect(jsonPath("$", hasSize(1)));
	}

	/**
	 * IL-1: der neueste zuerst, mit Datum, Dateiname oder Anzahl der Dateien, Buchungen und Zeitraum. Eine Buchung in
	 * zwei Dateien eines Imports zählt einmal; ein offener Import fehlt.
	 */
	@Test
	void listetDieUebernommenenImporte() throws Exception {
		String beide = gelesen(Map.of("Umsatzanzeige.csv", datei(GIRO),
				"Umsatzanzeige_Dezember.csv", giroDezember()));
		uebernehmen(beide, "").andExpect(status().isOk());
		String korrigiert = uebernommen("Umsatzanzeige_korrigiert.csv", giroMit("-100,00;EUR", "-110,00;EUR"));
		String offen = gelesen(Map.of("Umsatzanzeige.csv", datei(GIRO)));

		auflisten(haushalt)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].id").value(korrigiert))
				.andExpect(jsonPath("$[0].uebernommenAm").isNotEmpty())
				.andExpect(jsonPath("$[0].dateiname").value("Umsatzanzeige_korrigiert.csv"))
				.andExpect(jsonPath("$[0].dateien").value(1))
				.andExpect(jsonPath("$[0].buchungen").value(8))
				.andExpect(jsonPath("$[0].von").value("2026-11-02"))
				.andExpect(jsonPath("$[0].bis").value("2026-11-28"))
				.andExpect(jsonPath("$[1].id").value(beide))
				.andExpect(jsonPath("$[1].dateiname").value(nullValue()))
				.andExpect(jsonPath("$[1].dateien").value(2))
				.andExpect(jsonPath("$[1].buchungen").value(9))
				.andExpect(jsonPath("$[1].von").value("2026-11-02"))
				.andExpect(jsonPath("$[1].bis").value("2026-12-05"));
		loeschvorschau(haushalt, offen)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
	}

	/**
	 * IL-7, KB-8: Ein beim Import eingegebener Kontostand geht mit ihm. Nach dem einzigen Import hat das Konto keinen
	 * Kontostand mehr, und die IBAN lässt sich wieder ändern.
	 */
	@Test
	void eingegebenerKontostandGehtMitDemImport() throws Exception {
		String importId = gelesen(Map.of("Umsatzanzeige.csv", giroOhneSaldo()));
		uebernehmen(importId, ", \"kontostandBetrag\": \"1791.36\"").andExpect(status().isOk());

		loeschvorschau(haushalt, importId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.geloeschteBuchungen").value(8))
				.andExpect(jsonPath("$.kontostandVorher.wert").value("1791.36"))
				.andExpect(jsonPath("$.kontostandNachher").value(nullValue()))
				.andExpect(jsonPath("$.einzigerImport").value(true));
		loeschen(haushalt, importId).andExpect(status().isNoContent());

		assertThat(anzahl("bankkonto_saldo")).isZero();
		kontoAbrufen()
				.andExpect(jsonPath("$.kontostand").value(nullValue()))
				.andExpect(jsonPath("$.eingegebenerKontostand").value(nullValue()))
				.andExpect(jsonPath("$.ibanAenderbar").value(true));
	}

	/**
	 * Hat das Konto nach dem einzigen Import Buchungen von Hand, wird der Kontostand vor der ersten von ihnen zum
	 * Kontostand vor der ersten Buchung (BE-6): Der Kontostand ändert sich nur um die gelöschten Buchungen danach.
	 */
	@Test
	void buchungenVonHandBehaltenIhrenKontostand() throws Exception {
		String importId = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		buchungVonHand("1.00", "2026-11-30", "Kaffee", null, null);
		kontoAbrufen().andExpect(jsonPath("$.kontostand.wert").value("1790.36"));

		loeschvorschau(haushalt, importId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.geloeschteBuchungen").value(8))
				.andExpect(jsonPath("$.kontostandNachher.wert").value("1790.36"))
				.andExpect(jsonPath("$.einzigerImport").value(true));
		loeschen(haushalt, importId).andExpect(status().isNoContent());

		kontoAbrufen()
				.andExpect(jsonPath("$.kontostand.wert").value("1790.36"))
				.andExpect(jsonPath("$.stand").value(nullValue()))
				.andExpect(jsonPath("$.eingegebenerKontostand.datum").value("2026-11-29"))
				.andExpect(jsonPath("$.eingegebenerKontostand.betrag").value("1791.36"));
	}

	/** PR-12: Das Löschen ändert das Konto; die Vorschau eines offenen Imports ist danach veraltet. */
	@Test
	void vorschauEinesOffenenImportsVeraltet() throws Exception {
		String november = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		String offen = gelesen(Map.of("Umsatzanzeige_Dezember.csv", giroDezember()));
		long stand = buchungsstand();

		loeschen(haushalt, november).andExpect(status().isNoContent());

		mockMvc.perform(post("/api/finanzen/importe/{id}/uebernahme", offen).with(csrf())
						.with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"buchungsstand\": %d}".formatted(stand)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("VORSCHAU_VERALTET"));
	}

	/**
	 * AN-18: Die Rückfrage nennt die gelöschten Buchungen mit einer Kategorie von Hand; eine von einer Regel zählt
	 * nicht. Eine zusammengeführte Buchung von Hand behält ihre Kategorie, auch nach dem Löschen des Imports.
	 */
	@Test
	void kategorienVonHandGehenMitDemImport() throws Exception {
		UUID lebensmittel = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.LEBENSMITTEL);
		UUID wohnen = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.WOHNEN);
		String strom = buchungVonHand("85.00", "2026-11-03", "Strom", "Abschlag", "250.00");
		kategorieSetzen(strom, wohnen, "VON_HAND");
		String importId = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		List<UUID> importierte = jdbc.sql("SELECT id FROM buchung WHERE haushalt_id = ? AND id <> ? ORDER BY datum, id")
				.params(haushalt.haushaltId(), UUID.fromString(strom)).query(UUID.class).list();
		kategorieSetzen(importierte.get(0).toString(), lebensmittel, "VON_HAND");
		kategorieSetzen(importierte.get(1).toString(), lebensmittel, "REGEL");

		loeschvorschau(haushalt, importId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.wiederhergestellteBuchungen").value(1))
				.andExpect(jsonPath("$.kategorienVonHand").value(1));
		loeschen(haushalt, importId).andExpect(status().isNoContent());

		assertThat(jdbc.sql("SELECT * FROM buchung WHERE id = ?").param(UUID.fromString(strom)).query().singleRow())
				.containsEntry("herkunft", "VON_HAND")
				.containsEntry("kategorie_id", wohnen)
				.containsEntry("kategorie_herkunft", "VON_HAND");
	}

	/**
	 * Fertig, wenn: Die Kategorie ändert nicht den Buchungsstand; die Vorschau eines offenen Imports bleibt gültig, und
	 * die Übernahme läuft ohne {@code VORSCHAU_VERALTET}.
	 */
	@Test
	void kategorieAendernLaesstDieVorschauGueltig() throws Exception {
		uebernommen("Umsatzanzeige.csv", datei(GIRO));
		String kaffee = buchungVonHand("1.00", "2026-11-30", "Kaffee", null, null);
		String offen = gelesen(Map.of("Umsatzanzeige_Dezember.csv", giroDezember()));
		long stand = buchungsstand();
		UUID freizeit = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.FREIZEIT);

		mockMvc.perform(put("/api/finanzen/bankkonten/{id}/buchungen/{buchungId}", konto, kaffee).with(csrf())
						.with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"version": 0, "richtung": "AUSGABE", "betrag": "1.00", "datum": "2026-11-30",
								 "name": "Kaffee", "verwendungszweck": null, "kategorieId": "%s"}
								""".formatted(freizeit)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kategorieHerkunft").value("VON_HAND"));

		assertThat(buchungsstand()).isEqualTo(stand);
		uebernehmen(offen, "").andExpect(status().isOk());
	}

	private void kategorieSetzen(String buchungId, UUID kategorieId, String herkunft) {
		jdbc.sql("UPDATE buchung SET kategorie_id = ?, kategorie_herkunft = ? WHERE id = ?")
				.params(kategorieId, herkunft, UUID.fromString(buchungId)).update();
	}

	@Test
	void importEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String importId = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		auflisten(fremder).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		loeschvorschau(fremder, importId).andExpect(status().isNotFound());
		loeschen(fremder, importId).andExpect(status().isNotFound());
		assertThat(anzahl("kontoimport")).isOne();
	}

	/** HR-3: Ein sichtbares Konto eines anderen Mitglieds lässt sich nur ansehen, seine Importe nicht. */
	@Test
	void sichtbaresKontoEinesAnderenMitgliedsNurFuerInhaber() throws Exception {
		String importId = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		var anderes = haushalt.weiteresMitglied(jdbc);
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(konto))
				.update();

		auflisten(anderes).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		loeschvorschau(anderes, importId).andExpect(status().isForbidden());
		loeschen(anderes, importId).andExpect(status().isForbidden());
		assertThat(anzahl("buchung")).isEqualTo(8);
	}

	/** Einen Import auf dem privaten Konto eines anderen Mitglieds gibt es für den Nutzer nicht. */
	@Test
	void importAufPrivatemKontoEinesAnderenMitgliedsNichtGefunden() throws Exception {
		String importId = uebernommen("Umsatzanzeige.csv", datei(GIRO));
		var anderes = haushalt.weiteresMitglied(jdbc);

		auflisten(anderes).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		loeschvorschau(anderes, importId).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		loeschen(anderes, importId).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		assertThat(anzahl("kontoimport")).isOne();
		assertThat(anzahl("buchung")).isEqualTo(8);
	}

}
