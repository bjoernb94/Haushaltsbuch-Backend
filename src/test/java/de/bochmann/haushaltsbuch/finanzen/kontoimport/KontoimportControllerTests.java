package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung.Dateigrenzen;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO_IBAN;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.datei;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Endpunkte des Kontoimports, ohne den Job, der liest ({@code lesen.LesejobTests}). */
@IntegrationTest
class KontoimportControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private KontoimportVerfall verfall;

	private TestHaushalt haushalt;

	private String konto;

	@BeforeEach
	void haushalt() throws Exception {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		konto = kontoAnlegen(haushalt, "ING", null, GIRO_IBAN);
	}

	private String kontoAnlegen(TestHaushalt als, String bankSchluessel, String bankName, String iban)
			throws Exception {
		String antwort = mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf()).with(als.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(kontoJson(bankSchluessel, bankName, "EUR", iban)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(antwort, "$.id");
	}

	private static String kontoJson(String bankSchluessel, String bankName, String waehrung, String iban) {
		return """
				{"bankSchluessel": %s, "bankName": %s, "name": "Haushaltskonto", "kontotyp": "GIROKONTO",
				 "waehrung": "%s", "iban": "%s", "zinssatz": null}
				""".formatted(bankSchluessel == null ? "null" : "\"" + bankSchluessel + "\"",
				bankName == null ? "null" : "\"" + bankName + "\"", waehrung, iban);
	}

	private ResultActions anlegen(TestHaushalt als, String bankkontoId) throws Exception {
		return mockMvc.perform(post("/api/finanzen/bankkonten/{id}/importe", bankkontoId).with(csrf())
				.with(als.anmeldung()));
	}

	private String angelegt(TestHaushalt als, String bankkontoId) throws Exception {
		return JsonPath.read(anlegen(als, bankkontoId).andExpect(status().isCreated()).andReturn().getResponse()
				.getContentAsString(), "$.id");
	}

	private ResultActions hochladen(TestHaushalt als, String id, String name, byte[] inhalt) throws Exception {
		return mockMvc.perform(multipart("/api/finanzen/importe/{id}/dateien", id)
				.file(new MockMultipartFile("datei", name, "text/csv", inhalt))
				.with(csrf()).with(als.anmeldung()));
	}

	private String hochgeladen(String id, String name, byte[] inhalt) throws Exception {
		return JsonPath.read(hochladen(haushalt, id, name, inhalt).andExpect(status().isCreated()).andReturn()
				.getResponse().getContentAsString(), "$.id");
	}

	private ResultActions abrufen(TestHaushalt als, String id) throws Exception {
		return mockMvc.perform(get("/api/finanzen/importe/{id}", id).with(als.anmeldung()));
	}

	private ResultActions lesen(TestHaushalt als, String id) throws Exception {
		return mockMvc.perform(post("/api/finanzen/importe/{id}/lesen", id).with(csrf()).with(als.anmeldung()));
	}

	private ResultActions verwerfen(TestHaushalt als, String id) throws Exception {
		return mockMvc.perform(delete("/api/finanzen/importe/{id}", id).with(csrf()).with(als.anmeldung()));
	}

	private ResultActions dateiEntfernen(TestHaushalt als, String id, String dateiId) throws Exception {
		return mockMvc.perform(delete("/api/finanzen/importe/{id}/dateien/{dateiId}", id, dateiId).with(csrf())
				.with(als.anmeldung()));
	}

	/** Nach der Übernahme mit ihrem Zeitpunkt, wie die Datenbank ihn verlangt. */
	private void zustandSetzen(String id, String zustand) {
		jdbc.sql("UPDATE kontoimport SET zustand = ?, uebernommen_am = CASE WHEN ? = 'UEBERNOMMEN' THEN now() END"
						+ " WHERE id = ?")
				.params(zustand, zustand, UUID.fromString(id)).update();
	}

	private long anzahl(String tabelle) {
		return jdbc.sql("SELECT count(*) FROM " + tabelle + " WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(Long.class).single();
	}

	@Test
	void legtImportAn() throws Exception {
		var antwort = anlegen(haushalt, konto)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bankkontoId").value(konto))
				.andExpect(jsonPath("$.zustand").value("HOCHLADEN"))
				.andExpect(jsonPath("$.dateienGelesen").value(0))
				.andExpect(jsonPath("$.dateienGesamt").value(0))
				.andExpect(jsonPath("$.dateien", hasSize(0)))
				.andReturn().getResponse();

		String id = JsonPath.read(antwort.getContentAsString(), "$.id");
		assertThat(antwort.getHeader("Location")).endsWith("/api/finanzen/importe/" + id);
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", konto).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.offenerImport.id").value(id))
				.andExpect(jsonPath("$.offenerImport.zustand").value("HOCHLADEN"));
		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[0].bankkonten[0].offenerImport.id").value(id));
	}

	/** LE-5: höchstens ein offener Import je Konto, für andere Konten geht es. */
	@Test
	void zweiterOffenerImportKonflikt() throws Exception {
		String erster = angelegt(haushalt, konto);

		anlegen(haushalt, konto)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_OFFEN"));
		String anderesKonto = kontoAnlegen(haushalt, "ING", null, Testibans.deutsch(Testibans.ING, 99L));
		anlegen(haushalt, anderesKonto).andExpect(status().isCreated());
		// Nach der Übernahme ist er nicht mehr offen.
		zustandSetzen(erster, "UEBERNOMMEN");
		anlegen(haushalt, konto).andExpect(status().isCreated());
	}

	/** IM-11: Auszüge der Bank lassen sich noch nicht lesen, auch bei einer anderen Bank. */
	@Test
	void bankNichtLesbar() throws Exception {
		String deutscheBank = kontoAnlegen(haushalt, "DEUTSCHE_BANK", null,
				Testibans.deutsch(Testibans.DEUTSCHE_BANK, 1L));
		String andere = kontoAnlegen(haushalt, null, "Sparkasse Köln", "AT611904300234573201");

		anlegen(haushalt, deutscheBank)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BANK_NICHT_LESBAR"));
		anlegen(haushalt, andere)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BANK_NICHT_LESBAR"));
	}

	@Test
	void laedtDateienHochUndEntferntSie() throws Exception {
		String id = angelegt(haushalt, konto);

		hochladen(haushalt, id, "C:\\Downloads\\Umsatzanzeige\u202E.csv", datei(GIRO))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Umsatzanzeige.csv"))
				.andExpect(jsonPath("$.groesse").value(datei(GIRO).length))
				.andExpect(jsonPath("$.format").isEmpty())
				.andExpect(jsonPath("$.ergebnis").isEmpty());
		String zweite = hochgeladen(id, "zwei.csv", datei(GIRO));

		abrufen(haushalt, id)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.dateienGesamt").value(2))
				.andExpect(jsonPath("$.dateien[0].name").value("Umsatzanzeige.csv"))
				.andExpect(jsonPath("$.dateien[1].id").value(zweite));
		assertThat(jdbc.sql("SELECT pruefsumme FROM kontoimport_datei WHERE id = ?").param(UUID.fromString(zweite))
				.query(String.class).single()).hasSize(64);

		dateiEntfernen(haushalt, id, zweite).andExpect(status().isNoContent());
		abrufen(haushalt, id).andExpect(jsonPath("$.dateien", hasSize(1)));
		assertThat(anzahl("kontoimport_dateiinhalt")).isEqualTo(1);
		dateiEntfernen(haushalt, id, zweite).andExpect(status().isNotFound());
	}

	@Test
	void leereDateiAbgelehnt() throws Exception {
		String id = angelegt(haushalt, konto);

		hochladen(haushalt, id, "leer.csv", new byte[0])
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("DATEI_LEER"));
	}

	@Test
	void dateiOhneNamenAbgelehnt() throws Exception {
		String id = angelegt(haushalt, konto);

		hochladen(haushalt, id, " \t ", datei(GIRO))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	/** IM-10: höchstens 10 MB je Datei. */
	@Test
	void zuGrosseDateiAbgelehnt() throws Exception {
		String id = angelegt(haushalt, konto);

		hochladen(haushalt, id, "gross.pdf", new byte[(int) Dateigrenzen.JE_DATEI.toBytes() + 1])
				.andExpect(status().isContentTooLarge())
				.andExpect(jsonPath("$.code").value("DATEI_ZU_GROSS"));
		hochladen(haushalt, id, "genau.pdf", new byte[(int) Dateigrenzen.JE_DATEI.toBytes()])
				.andExpect(status().isCreated());
	}

	/** Höchstens 100 MB je Import; die Größe der vorhandenen steht in der Tabelle. */
	@Test
	void importZuGrossAbgelehnt() throws Exception {
		String id = angelegt(haushalt, konto);
		String vorhandene = hochgeladen(id, "eins.csv", datei(GIRO));
		jdbc.sql("UPDATE kontoimport_datei SET groesse = ? WHERE id = ?")
				.params(Dateigrenzen.JE_IMPORT.toBytes() - 10, UUID.fromString(vorhandene)).update();

		hochladen(haushalt, id, "zwei.csv", new byte[11])
				.andExpect(status().isContentTooLarge())
				.andExpect(jsonPath("$.code").value("IMPORT_ZU_GROSS"));
		hochladen(haushalt, id, "drei.csv", new byte[10]).andExpect(status().isCreated());
	}

	/**
	 * Höchstens 500 MB in allen offenen Importen des Haushalts, weil er beliebig viele Konten haben kann; übernommene
	 * zählen nicht, ihr Inhalt ist gelöscht.
	 */
	@Test
	void dateienImHaushaltZuGrossAbgelehnt() throws Exception {
		String uebernommen = angelegt(haushalt, konto);
		groesseSetzen(hochgeladen(uebernommen, "alt.csv", datei(GIRO)), Dateigrenzen.JE_HAUSHALT.toBytes());
		zustandSetzen(uebernommen, "UEBERNOMMEN");
		String offen = angelegt(haushalt, kontoAnlegen(haushalt, "ING", null, Testibans.deutsch(Testibans.ING, 4711)));
		groesseSetzen(hochgeladen(offen, "eins.csv", datei(GIRO)), Dateigrenzen.JE_HAUSHALT.toBytes() - 10);
		String id = angelegt(haushalt, kontoAnlegen(haushalt, "ING", null, Testibans.deutsch(Testibans.ING, 4712)));

		hochladen(haushalt, id, "zwei.csv", new byte[11])
				.andExpect(status().isContentTooLarge())
				.andExpect(jsonPath("$.code").value("DATEIEN_IM_HAUSHALT_ZU_GROSS"));
		hochladen(haushalt, id, "drei.csv", new byte[10]).andExpect(status().isCreated());
	}

	private void groesseSetzen(String dateiId, long groesse) {
		jdbc.sql("UPDATE kontoimport_datei SET groesse = ? WHERE id = ?").params(groesse, UUID.fromString(dateiId))
				.update();
	}

	@Test
	void lesenStarten() throws Exception {
		String id = angelegt(haushalt, konto);
		lesen(haushalt, id)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_OHNE_DATEIEN"));
		hochgeladen(id, "umsaetze.csv", datei(GIRO));

		lesen(haushalt, id)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.zustand").value("LESEN"))
				.andExpect(jsonPath("$.dateienGelesen").value(0))
				.andExpect(jsonPath("$.dateienGesamt").value(1));
		assertThat(jdbc.sql("SELECT gestartet_von FROM kontoimport WHERE id = ?").param(UUID.fromString(id))
				.query(UUID.class).single()).isEqualTo(haushalt.nutzerId());
		// Läuft es schon, ändert sich nichts.
		lesen(haushalt, id).andExpect(status().isOk()).andExpect(jsonPath("$.zustand").value("LESEN"));
	}

	/** Während gelesen wird, bleiben die Dateien, wie sie sind. */
	@Test
	void dateienWaehrendDesLesensNichtAenderbar() throws Exception {
		String id = angelegt(haushalt, konto);
		String dateiId = hochgeladen(id, "umsaetze.csv", datei(GIRO));
		lesen(haushalt, id).andExpect(status().isOk());

		hochladen(haushalt, id, "noch.csv", datei(GIRO))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
		dateiEntfernen(haushalt, id, dateiId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
	}

	/** „Zurück“ aus der Vorschau und „Erneut versuchen“: Dateien ändern setzt auf HOCHLADEN zurück. */
	@Test
	void dateienAendernNachDemLesenGehtZurueckZumHochladen() throws Exception {
		String id = angelegt(haushalt, konto);
		hochgeladen(id, "umsaetze.csv", datei(GIRO));
		zustandSetzen(id, "PRUEFEN");

		lesen(haushalt, id)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
		hochgeladen(id, "noch.csv", datei(GIRO));
		abrufen(haushalt, id).andExpect(jsonPath("$.zustand").value("HOCHLADEN"));

		zustandSetzen(id, "FEHLGESCHLAGEN");
		lesen(haushalt, id).andExpect(status().isOk()).andExpect(jsonPath("$.zustand").value("LESEN"));
	}

	/** LE-3: auch während gelesen wird; Dateien und Inhalte gehen mit. */
	@Test
	void verwirftImport() throws Exception {
		String id = angelegt(haushalt, konto);
		hochgeladen(id, "umsaetze.csv", datei(GIRO));
		lesen(haushalt, id).andExpect(status().isOk());

		verwerfen(haushalt, id).andExpect(status().isNoContent());

		abrufen(haushalt, id).andExpect(status().isNotFound());
		assertThat(anzahl("kontoimport")).isZero();
		assertThat(anzahl("kontoimport_datei")).isZero();
		assertThat(anzahl("kontoimport_dateiinhalt")).isZero();
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", konto).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.offenerImport").isEmpty());
	}

	/** Einen übernommenen Import löscht man nur als Ganzes ({@code KontoimportLoeschenTests}). */
	@Test
	void uebernommenerImportNichtAenderbar() throws Exception {
		String id = angelegt(haushalt, konto);
		zustandSetzen(id, "UEBERNOMMEN");

		hochladen(haushalt, id, "umsaetze.csv", datei(GIRO))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
	}

	/** KB-6: Mit dem Konto ist auch der Import weg. */
	@Test
	void kontoLoeschenLoeschtImport() throws Exception {
		String id = angelegt(haushalt, konto);
		hochgeladen(id, "umsaetze.csv", datei(GIRO));

		mockMvc.perform(delete("/api/finanzen/bankkonten/{id}", konto).param("version", "0").with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isNoContent());

		assertThat(anzahl("kontoimport")).isZero();
		assertThat(anzahl("kontoimport_dateiinhalt")).isZero();
	}

	/** KB-4, KB-8: Ein offener Import sperrt Währung und IBAN. */
	@Test
	void offenerImportSperrtWaehrungUndIban() throws Exception {
		String id = angelegt(haushalt, konto);

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", konto).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.waehrungAenderbar").value(false))
				.andExpect(jsonPath("$.ibanAenderbar").value(false));
		mockMvc.perform(put("/api/finanzen/bankkonten/{id}", konto).with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(kontoJson("ING", null, "USD", Testibans.deutsch(Testibans.ING, 7L))
								.replaceFirst("\\{", "{\"version\": 0, ")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'waehrung')].code").value("NichtAenderbar"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'iban')].code").value("NichtAenderbar"));

		verwerfen(haushalt, id).andExpect(status().isNoContent());
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", konto).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.waehrungAenderbar").value(true))
				.andExpect(jsonPath("$.ibanAenderbar").value(true));
	}

	/** Ein übernommener Import sperrt die IBAN weiter, die Währung nur über seine Buchungen. */
	@Test
	void uebernommenerImportSperrtIban() throws Exception {
		zustandSetzen(angelegt(haushalt, konto), "UEBERNOMMEN");

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", konto).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.offenerImport").isEmpty())
				.andExpect(jsonPath("$.waehrungAenderbar").value(true))
				.andExpect(jsonPath("$.ibanAenderbar").value(false));
	}

	/** Pflicht-Test: Importe eines anderen Haushalts gibt es nicht. */
	@Test
	void importEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String id = angelegt(haushalt, konto);
		String dateiId = hochgeladen(id, "umsaetze.csv", datei(GIRO));
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		anlegen(fremder, konto).andExpect(status().isNotFound());
		abrufen(fremder, id).andExpect(status().isNotFound());
		hochladen(fremder, id, "fremd.csv", datei(GIRO)).andExpect(status().isNotFound());
		dateiEntfernen(fremder, id, dateiId).andExpect(status().isNotFound());
		lesen(fremder, id).andExpect(status().isNotFound());
		verwerfen(fremder, id).andExpect(status().isNotFound());
		abrufen(haushalt, id).andExpect(jsonPath("$.dateien", hasSize(1)));
	}

	/** HR-3: Ein sichtbares Konto eines anderen Mitglieds lässt sich nur ansehen, nicht importieren. */
	@Test
	void sichtbaresKontoEinesAnderenMitgliedsNurFuerInhaber() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		String id = angelegt(haushalt, konto);
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(konto))
				.update();

		anlegen(anderes, konto)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		abrufen(anderes, id)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		hochladen(anderes, id, "umsaetze.csv", datei(GIRO)).andExpect(status().isForbidden());
		verwerfen(anderes, id).andExpect(status().isForbidden());
	}

	/**
	 * Einen Import auf dem privaten Konto eines anderen Mitglieds gibt es für den Nutzer nicht: 404 wie bei einer
	 * unbekannten ID, und der Import bleibt, wie er ist.
	 */
	@Test
	void importAufPrivatemKontoEinesAnderenMitgliedsNichtGefunden() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		String id = angelegt(haushalt, konto);
		String dateiId = hochgeladen(id, "umsaetze.csv", datei(GIRO));

		nichtGefunden(anlegen(anderes, konto));
		nichtGefunden(abrufen(anderes, id));
		nichtGefunden(hochladen(anderes, id, "weitere.csv", datei(GIRO)));
		nichtGefunden(dateiEntfernen(anderes, id, dateiId));
		nichtGefunden(lesen(anderes, id));
		nichtGefunden(mockMvc.perform(put("/api/finanzen/importe/{id}/entscheidungen", id).with(csrf())
				.with(anderes.anmeldung()).contentType(MediaType.APPLICATION_JSON).content("{}")));

		abrufen(haushalt, id)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.zustand").value("HOCHLADEN"))
				.andExpect(jsonPath("$.dateien", hasSize(1)))
				.andExpect(jsonPath("$.dateien[0].id").value(dateiId));
		assertThat(anzahl("kontoimport")).isOne();
	}

	private static void nichtGefunden(ResultActions antwort) throws Exception {
		antwort.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	/** Unbestätigte Importe verfallen 7 Tage nach der letzten Änderung, übernommene nie. */
	@Test
	void verfallNachSiebenTagen() throws Exception {
		String alt = angelegt(haushalt, konto);
		hochgeladen(alt, "umsaetze.csv", datei(GIRO));
		String frisch = angelegt(haushalt, kontoAnlegen(haushalt, "ING", null, Testibans.deutsch(Testibans.ING, 8L)));
		String uebernommen = angelegt(haushalt, kontoAnlegen(haushalt, "ING", null,
				Testibans.deutsch(Testibans.ING, 9L)));
		zustandSetzen(uebernommen, "UEBERNOMMEN");
		Instant vorAchtTagen = Instant.now().minus(Duration.ofDays(8));
		for (String id : new String[] {alt, uebernommen}) {
			jdbc.sql("UPDATE kontoimport SET letzte_aenderung_am = ? WHERE id = ?")
					.params(java.sql.Timestamp.from(vorAchtTagen), UUID.fromString(id)).update();
		}
		jdbc.sql("UPDATE kontoimport SET letzte_aenderung_am = ? WHERE id = ?")
				.params(java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(6))), UUID.fromString(frisch))
				.update();

		verfall.ausfuehren();

		abrufen(haushalt, alt).andExpect(status().isNotFound());
		abrufen(haushalt, frisch).andExpect(status().isOk());
		abrufen(haushalt, uebernommen).andExpect(status().isOk());
		assertThat(anzahl("kontoimport_datei")).isZero();
	}

	/** Abfragen des Fortschritts verlängern die Frist nicht, Hochladen schon. */
	@Test
	void nurAenderungenVerlaengernDieFrist() throws Exception {
		String id = angelegt(haushalt, konto);
		Instant vorher = letzteAenderung(id);

		abrufen(haushalt, id).andExpect(status().isOk());
		assertThat(letzteAenderung(id)).isEqualTo(vorher);
		hochgeladen(id, "umsaetze.csv", datei(GIRO));
		assertThat(letzteAenderung(id)).isAfter(vorher);
	}

	private Instant letzteAenderung(String id) {
		return jdbc.sql("SELECT letzte_aenderung_am FROM kontoimport WHERE id = ?").param(UUID.fromString(id))
				.query(java.sql.Timestamp.class).single().toInstant();
	}

}
