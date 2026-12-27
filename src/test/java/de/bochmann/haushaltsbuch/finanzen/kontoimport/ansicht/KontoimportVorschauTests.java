package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen.Testlesen;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO_IBAN;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.datei;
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
 * Vorschau und Entscheidungen eines Imports über die Endpunkte, mit echten Dateien der ING. Die Fälle der Berechnung
 * stehen in {@link VorschauberechnungTests}.
 */
@IntegrationTest
class KontoimportVorschauTests {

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

	private String importId;

	@BeforeEach
	void importAnlegen() throws Exception {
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
		importId = JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten/{id}/importe", konto).with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private String hochladen(String name, byte[] inhalt) throws Exception {
		return JsonPath.read(mockMvc.perform(multipart("/api/finanzen/importe/{id}/dateien", importId)
						.file(new MockMultipartFile("datei", name, "text/csv", inhalt))
						.with(csrf()).with(haushalt.anmeldung()))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private void lesen() throws Exception {
		mockMvc.perform(post("/api/finanzen/importe/{id}/lesen", importId).with(csrf()).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
		Testlesen.allesLesen(kontext);
	}

	private ResultActions vorschau(TestHaushalt als) throws Exception {
		return mockMvc.perform(get("/api/finanzen/importe/{id}/vorschau", importId).with(als.anmeldung()));
	}

	private ResultActions dubletten(TestHaushalt als, String dateiId) throws Exception {
		return mockMvc.perform(get("/api/finanzen/importe/{id}/vorschau/dateien/{dateiId}/dubletten", importId,
				dateiId).with(als.anmeldung()));
	}

	private ResultActions entscheiden(TestHaushalt als, String json) throws Exception {
		return mockMvc.perform(put("/api/finanzen/importe/{id}/entscheidungen", importId).with(csrf())
				.with(als.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private long anzahl(String tabelle) {
		return jdbc.sql("SELECT count(*) FROM " + tabelle + " WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(Long.class).single();
	}

	private long buchungsstand() {
		return jdbc.sql("SELECT buchungsstand FROM bankkonto WHERE id = ?").param(UUID.fromString(konto))
				.query(Long.class).single();
	}

	/** Spec-Tabelle „Erster Import mit PDF oder XML“, hier mit einer CSV mit Saldo (KS-2). */
	@Test
	void ersterImportMitSaldo() throws Exception {
		String dateiId = hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		vorschau(haushalt)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(importId))
				.andExpect(jsonPath("$.bankkontoId").value(konto))
				.andExpect(jsonPath("$.buchungsstand").value(buchungsstand()))
				.andExpect(jsonPath("$.neueBuchungen").value(8))
				.andExpect(jsonPath("$.schonVorhanden").value(0))
				.andExpect(jsonPath("$.von").value("2026-11-02"))
				.andExpect(jsonPath("$.bis").value("2026-11-28"))
				.andExpect(jsonPath("$.kontostandDanach").value("1791.36"))
				.andExpect(jsonPath("$.dateienGelesen").value(1))
				.andExpect(jsonPath("$.dateienGesamt").value(1))
				.andExpect(jsonPath("$.kontostand").value(nullValue()))
				.andExpect(jsonPath("$.ausgelassen", hasSize(0)))
				.andExpect(jsonPath("$.ergaenzt", hasSize(1)))
				.andExpect(jsonPath("$.ergaenzt[0].herkunft").value("ANFANGSBESTAND"))
				.andExpect(jsonPath("$.ergaenzt[0].datum").value("2026-11-01"))
				.andExpect(jsonPath("$.ergaenzt[0].betrag").value("250.00"))
				.andExpect(jsonPath("$.ergaenzt[0].berechnung.grund").value("AELTESTER_AUSZUG"))
				.andExpect(jsonPath("$.ergaenzt[0].berechnung.datei").value("Umsatzanzeige.csv"))
				.andExpect(jsonPath("$.ergaenzt[0].bisherDatum").value(nullValue()))
				.andExpect(jsonPath("$.jahre", hasSize(1)))
				.andExpect(jsonPath("$.jahre[0].jahr").value(2026))
				.andExpect(jsonPath("$.jahre[0].dateien").value(1))
				.andExpect(jsonPath("$.jahre[0].buchungen").value(8))
				.andExpect(jsonPath("$.jahre[0].eintraege[0].id").value(dateiId))
				.andExpect(jsonPath("$.jahre[0].eintraege[0].name").value("Umsatzanzeige.csv"))
				.andExpect(jsonPath("$.jahre[0].eintraege[0].ergebnis").value("GELESEN"));
	}

	/**
	 * Die Auszüge übernommener Importe zählen mit: Ihr Saldo ist bekannt, deshalb fragt die Vorschau nicht nach dem
	 * Kontostand. Übernommen wird erst mit #325, hier nachgestellt über den Zustand; die Buchungen fehlen deshalb im
	 * Konto und sind neu.
	 */
	@Test
	void auszuegeUebernommenerImporteZaehlenMit() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		jdbc.sql("UPDATE kontoimport SET zustand = 'UEBERNOMMEN' WHERE id = ?").param(UUID.fromString(importId))
				.update();
		importId = JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten/{id}/importe", konto).with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		lesen();

		vorschau(haushalt)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.neueBuchungen").value(8))
				.andExpect(jsonPath("$.kontostand").value(nullValue()));
	}

	/**
	 * Dieselbe Datei zweimal in einem Import: Die zweite besteht nur aus eindeutigen Dubletten der ersten und ist
	 * ausgelassen (PR-11); die einzelnen kommen über einen eigenen Abruf. Die Auswahl rechnet sofort mit (PR-3).
	 */
	@Test
	void dublettenJeDateiUndEinzeln() throws Exception {
		String erste = hochladen("Umsatzanzeige.csv", datei(GIRO));
		String zweite = hochladen("Umsatzanzeige_Kopie.csv", datei(GIRO));
		lesen();

		vorschau(haushalt)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.neueBuchungen").value(8))
				.andExpect(jsonPath("$.schonVorhanden").value(8))
				.andExpect(jsonPath("$.kontostandDanach").value("1791.36"))
				.andExpect(jsonPath("$.dubletten", hasSize(1)))
				.andExpect(jsonPath("$.dubletten[0].id").value(zweite))
				.andExpect(jsonPath("$.dubletten[0].name").value("Umsatzanzeige_Kopie.csv"))
				.andExpect(jsonPath("$.dubletten[0].buchungen").value(8))
				.andExpect(jsonPath("$.dubletten[0].dubletten").value(8))
				.andExpect(jsonPath("$.dubletten[0].auswahl").value("AUSLASSEN"))
				.andExpect(jsonPath("$.dubletten[0].nurDubletten").value(true))
				.andExpect(jsonPath("$.dubletten[0].einzelnGewaehlt").value(false))
				.andExpect(jsonPath("$.dubletten[0].einzeln", hasSize(0)))
				.andExpect(jsonPath("$.nichtGefunden", hasSize(0)));
		dubletten(haushalt, zweite)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dateiId").value(zweite))
				.andExpect(jsonPath("$.name").value("Umsatzanzeige_Kopie.csv"))
				.andExpect(jsonPath("$.dubletten", hasSize(8)))
				.andExpect(jsonPath("$.dubletten[0].position").value(0))
				.andExpect(jsonPath("$.dubletten[0].datum").value("2026-11-02"))
				.andExpect(jsonPath("$.dubletten[0].betrag").value("-85.00"))
				.andExpect(jsonPath("$.dubletten[0].nameLautBank").value("Stadtwerke Musterstadt GmbH"))
				.andExpect(jsonPath("$.dubletten[0].verwendungszweck").value("Abschlag Strom Vertrag 4711"))
				.andExpect(jsonPath("$.dubletten[0].treffer").value("EINDEUTIG"))
				.andExpect(jsonPath("$.dubletten[0].auswahl").value("ZUSAMMENFUEHREN"))
				.andExpect(jsonPath("$.dubletten[0].gegenstueck.buchungId").value(nullValue()))
				.andExpect(jsonPath("$.dubletten[0].gegenstueck.dateiId").value(erste))
				.andExpect(jsonPath("$.dubletten[0].gegenstueck.dateiname").value("Umsatzanzeige.csv"))
				.andExpect(jsonPath("$.dubletten[0].gegenstueck.position").value(0))
				.andExpect(jsonPath("$.dubletten[0].gegenstueck.nameLautBank").value("Stadtwerke Musterstadt GmbH"));
		dubletten(haushalt, erste)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dubletten", hasSize(0)));

		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": null,
				 "dateien": [{"dateiId": "%s", "auswahl": "BEIDE_BEHALTEN",
				              "einzeln": [{"position": 0, "auswahl": "ZUSAMMENFUEHREN"}]},
				             {"dateiId": "%s", "auswahl": "AUSLASSEN", "einzeln": null}],
				 "nichtGefunden": null}
				""".formatted(zweite, UUID.randomUUID()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.neueBuchungen").value(15))
				.andExpect(jsonPath("$.schonVorhanden").value(1))
				.andExpect(jsonPath("$.dubletten[0].auswahl").value("BEIDE_BEHALTEN"))
				.andExpect(jsonPath("$.dubletten[0].einzelnGewaehlt").value(true))
				.andExpect(jsonPath("$.dubletten[0].einzeln[0].position").value(0))
				.andExpect(jsonPath("$.dubletten[0].einzeln[0].auswahl").value("ZUSAMMENFUEHREN"));
		dubletten(haushalt, zweite)
				.andExpect(jsonPath("$.dubletten[0].auswahl").value("ZUSAMMENFUEHREN"))
				.andExpect(jsonPath("$.dubletten[1].auswahl").value("BEIDE_BEHALTEN"));
		vorschau(haushalt).andExpect(jsonPath("$.neueBuchungen").value(15));
	}

	/**
	 * PR-10: Eine Buchung von Hand, die im Auszug fehlt, ist voreingestellt behalten; „Beim Import löschen“ rechnet
	 * sofort mit, gelöscht wird aber erst bei der Übernahme.
	 */
	@Test
	void nichtGefundeneBuchungBehaltenOderLoeschen() throws Exception {
		String buchung = JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten/{id}/buchungen", konto)
						.with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"richtung": "AUSGABE", "betrag": "3.33", "datum": "2026-11-15", "name": "Kiosk",
								 "verwendungszweck": null, "kontostandDavor": "250.00"}
								"""))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		vorschau(haushalt)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.neueBuchungen").value(8))
				.andExpect(jsonPath("$.dubletten", hasSize(0)))
				.andExpect(jsonPath("$.kontostandDanach").value("1788.03"))
				.andExpect(jsonPath("$.stand").value("2026-11-28"))
				.andExpect(jsonPath("$.kontostandLautAuszug").value("1791.36"))
				.andExpect(jsonPath("$.nichtGefunden", hasSize(1)))
				.andExpect(jsonPath("$.nichtGefunden[0].id").value(buchung))
				.andExpect(jsonPath("$.nichtGefunden[0].datum").value("2026-11-15"))
				.andExpect(jsonPath("$.nichtGefunden[0].betrag").value("-3.33"))
				.andExpect(jsonPath("$.nichtGefunden[0].name").value("Kiosk"))
				.andExpect(jsonPath("$.nichtGefunden[0].auswahl").value("BEHALTEN"));

		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": null, "dateien": [],
				 "nichtGefunden": [{"buchungId": "%s", "auswahl": "LOESCHEN"}]}
				""".formatted(buchung))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostandDanach").value("1791.36"))
				.andExpect(jsonPath("$.nichtGefunden[0].auswahl").value("LOESCHEN"));

		assertThat(anzahl("buchung")).isOne();
	}

	@Test
	void entscheidungenGeprueft() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": null,
				 "dateien": [{"dateiId": null, "auswahl": "ZUSAMMENFUEHREN",
				              "einzeln": [{"position": -1, "auswahl": null}]}],
				 "nichtGefunden": [{"buchungId": null, "auswahl": "WEG"}]}
				""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": null,
				 "dateien": [{"dateiId": null, "auswahl": "ZUSAMMENFUEHREN",
				              "einzeln": [{"position": -1, "auswahl": null}]}],
				 "nichtGefunden": [{"buchungId": null, "auswahl": "LOESCHEN"}]}
				""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder", hasSize(4)));
	}

	/** KS-3: Ohne Saldo fragt die Vorschau; die Antwort bleibt gespeichert und rechnet sofort mit. */
	@Test
	void kontostandFrageMitAntwort() throws Exception {
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		lesen();

		vorschau(haushalt)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostandDanach").value(nullValue()))
				.andExpect(jsonPath("$.kontostand.art").value("FRAGE"))
				.andExpect(jsonPath("$.kontostand.datum").value("2026-11-28"))
				.andExpect(jsonPath("$.kontostand.antwortPflicht").value(true))
				.andExpect(jsonPath("$.kontostand.beantwortet").value(false))
				.andExpect(jsonPath("$.ergaenzt[0].datum").value("2026-11-01"))
				.andExpect(jsonPath("$.ergaenzt[0].betrag").value(nullValue()));

		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": "1791.36"}
				""")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostandDanach").value("1791.36"))
				.andExpect(jsonPath("$.kontostand.betrag").value("1791.36"))
				.andExpect(jsonPath("$.kontostand.beantwortet").value(true))
				.andExpect(jsonPath("$.ergaenzt[0].betrag").value("250.00"))
				.andExpect(jsonPath("$.ergaenzt[0].berechnung.grund").value("EINGEGEBENER_KONTOSTAND"))
				.andExpect(jsonPath("$.ergaenzt[0].berechnung.saldoDanach").value("1791.36"));

		vorschau(haushalt).andExpect(jsonPath("$.kontostand.betrag").value("1791.36"));
	}

	/** Fertig, wenn: Die Vorschau ändert nichts am Konto. */
	@Test
	void vorschauAendertNichtsAmKonto() throws Exception {
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		lesen();
		long vorher = buchungsstand();

		vorschau(haushalt).andExpect(status().isOk());
		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": "1000.00"}
				""").andExpect(status().isOk());

		assertThat(anzahl("buchung")).isZero();
		assertThat(anzahl("bankkonto_kontostand")).isZero();
		assertThat(buchungsstand()).isEqualTo(vorher);
	}

	/**
	 * Eine neue Datei verwirft die Antwort zum Kontostand (Kommentar in #323); die Auswahl bei Dubletten der
	 * unveränderten Dateien bleibt (#324).
	 */
	@Test
	void dateienAendernVerwirftNurDieAntwortZumKontostand() throws Exception {
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		String zweite = hochladen("Umsatzanzeige_2.csv", giroOhneSaldo());
		lesen();
		entscheiden(haushalt, """
				{"kontostandAntwort": "NEIN", "kontostandBetrag": "1000.00",
				 "dateien": [{"dateiId": "%s", "auswahl": "BEIDE_BEHALTEN", "einzeln": []}], "nichtGefunden": []}
				""".formatted(zweite)).andExpect(status().isOk());

		hochladen("Umsatzanzeige_3.csv", giroOhneSaldo());
		lesen();

		vorschau(haushalt)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostand.betrag").value(nullValue()))
				.andExpect(jsonPath("$.kontostand.beantwortet").value(false))
				.andExpect(jsonPath("$.dubletten", hasSize(2)))
				.andExpect(jsonPath("$.dubletten[0].id").value(zweite))
				.andExpect(jsonPath("$.dubletten[0].auswahl").value("BEIDE_BEHALTEN"))
				.andExpect(jsonPath("$.dubletten[1].auswahl").value("AUSLASSEN"));
	}

	/** Eine entfernte Datei nimmt ihre Auswahl mit. */
	@Test
	void dateiEntfernenLoeschtIhreAuswahl() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		String zweite = hochladen("Umsatzanzeige_2.csv", datei(GIRO));
		lesen();
		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": null,
				 "dateien": [{"dateiId": "%s", "auswahl": "BEIDE_BEHALTEN",
				              "einzeln": [{"position": 3, "auswahl": "ZUSAMMENFUEHREN"}]}], "nichtGefunden": []}
				""".formatted(zweite)).andExpect(status().isOk());
		assertThat(auswahlZu(zweite)).isEqualTo(2);

		mockMvc.perform(delete("/api/finanzen/importe/{id}/dateien/{dateiId}", importId, zweite).with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isNoContent());

		assertThat(auswahlZu(zweite)).isZero();
	}

	/** Gespeicherte Auswahl zu einer Datei, für alle Dubletten und einzelne. */
	private long auswahlZu(String dateiId) {
		return jdbc.sql("SELECT (SELECT count(*) FROM kontoimport_dateiauswahl WHERE kontoimport_datei_id = :datei)"
						+ " + (SELECT count(*) FROM kontoimport_einzelauswahl WHERE kontoimport_datei_id = :datei)")
				.param("datei", UUID.fromString(dateiId)).query(Long.class).single();
	}

	@Test
	void vorschauErstNachDemLesen() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));

		vorschau(haushalt)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
		entscheiden(haushalt, """
				{"kontostandAntwort": "JA", "kontostandBetrag": null}
				""")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
	}

	@Test
	void betragGeprueft() throws Exception {
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		lesen();

		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": "12,50"}
				""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("kontostandBetrag"))
				.andExpect(jsonPath("$.felder[0].code").value("Dezimalzahl"));
		entscheiden(haushalt, """
				{"kontostandAntwort": null, "kontostandBetrag": "12.505"}
				""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].code").value("Digits"));
		vorschau(haushalt).andExpect(jsonPath("$.kontostand.betrag").value(nullValue()));
	}

	@Test
	void importEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String datei = hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		vorschau(fremder).andExpect(status().isNotFound());
		dubletten(fremder, datei).andExpect(status().isNotFound());
		entscheiden(fremder, """
				{"kontostandAntwort": "JA", "kontostandBetrag": null}
				""").andExpect(status().isNotFound());
	}

	@Test
	void dublettenEinerUnbekanntenDateiNichtGefunden() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		dubletten(haushalt, UUID.randomUUID().toString())
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	/** HR-3: Ein sichtbares Konto eines anderen Mitglieds lässt sich nur ansehen, nicht importieren. */
	@Test
	void sichtbaresKontoEinesAnderenMitgliedsNurFuerInhaber() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		var anderes = haushalt.weiteresMitglied(jdbc);
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(konto))
				.update();

		vorschau(anderes)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		dubletten(anderes, UUID.randomUUID().toString())
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		entscheiden(anderes, """
				{"kontostandAntwort": "JA", "kontostandBetrag": null}
				""")
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
	}

}
