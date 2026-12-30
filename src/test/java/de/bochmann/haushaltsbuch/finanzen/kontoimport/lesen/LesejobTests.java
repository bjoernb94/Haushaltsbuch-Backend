package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO_IBAN;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.TAGESGELD_LEER;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.datei;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.giroMit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Der Job, der Dateien liest. Er läuft in Tests nicht von allein; die Tests rufen ihn auf, so oft wie nötig. Ein
 * Neustart ist nachgestellt über den Stand in der Datenbank: Mehr als dort steht, weiß der Job auch nach einem
 * echten Neustart nicht.
 */
@IntegrationTest
class LesejobTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private Lesejob lesejob;

	@Autowired
	private Lesevorgang lesevorgang;

	@Autowired
	private Leseauftraege leseauftraege;

	@Autowired
	private TaskScheduler scheduler;

	private TestHaushalt haushalt;

	private String importId;

	@BeforeEach
	void importAnlegen() throws Exception {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		String konto = JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf())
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

	private void lesenStarten() throws Exception {
		mockMvc.perform(post("/api/finanzen/importe/{id}/lesen", importId).with(csrf()).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
	}

	private ResultActions abrufen() throws Exception {
		return mockMvc.perform(get("/api/finanzen/importe/{id}", importId).with(haushalt.anmeldung()));
	}

	private int leseversuche(String dateiId) {
		return jdbc.sql("SELECT leseversuche FROM kontoimport_datei WHERE id = ?").param(UUID.fromString(dateiId))
				.query(Integer.class).single();
	}

	private Leseauftraege.Leseauftrag auftrag() {
		return new Leseauftraege.Leseauftrag(UUID.fromString(importId), haushalt.haushaltId());
	}

	/** Fertig, wenn: Ein Import mit CSV der ING läuft vom Hochladen bis PRUEFEN. */
	@Test
	void liestCsvDerIngBisZurPruefung() throws Exception {
		String dateiId = hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesenStarten();

		lesejob.ausfuehren();

		abrufen()
				.andExpect(jsonPath("$.zustand").value("PRUEFEN"))
				.andExpect(jsonPath("$.dateienGelesen").value(1))
				.andExpect(jsonPath("$.dateien[0].format").value("CSV"))
				.andExpect(jsonPath("$.dateien[0].ergebnis").value("GELESEN"));
		var auszug = jdbc.sql("SELECT id, iban, waehrung, von, bis, endsaldo FROM kontoauszug"
						+ " WHERE kontoimport_datei_id = ?").param(UUID.fromString(dateiId))
				.query((zeile, nummer) -> new Object[] {zeile.getObject("id", UUID.class), zeile.getString("iban"),
						zeile.getString("waehrung"), zeile.getObject("von", LocalDate.class),
						zeile.getObject("bis", LocalDate.class), zeile.getBigDecimal("endsaldo")})
				.single();
		assertThat(auszug).containsExactly(auszug[0], GIRO_IBAN, "EUR", LocalDate.of(2026, 11, 2),
				LocalDate.of(2026, 11, 28), new BigDecimal("1791.36"));
		assertThat(jdbc.sql("SELECT name FROM kontoauszug_zeile WHERE kontoauszug_id = ? ORDER BY position")
				.param(auszug[0]).query(String.class).list())
				.hasSize(8)
				.startsWith("Stadtwerke Musterstadt GmbH")
				.endsWith("Musterbank Depot");
		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[0].bankkonten[0].offenerImport.zustand").value("PRUEFEN"));
	}

	/** Eine kaputte Datei beendet den Import nicht; jede bekommt ihren Grund, im Log mit Meldung. */
	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void ausgelasseneDateienHaltenDenImportNichtAuf(CapturedOutput ausgabe) throws Exception {
		String kaputt = hochladen("kaputt.csv", giroMit("-85,00;EUR", "-85,0x;EUR"));
		hochladen("dollar.csv", giroMit(";EUR", ";USD"));
		hochladen("brief.txt", "Sehr geehrte Damen und Herren".getBytes(StandardCharsets.UTF_8));
		hochladen("umsaetze.csv", datei(GIRO));
		lesenStarten();

		lesejob.ausfuehren();

		abrufen()
				.andExpect(jsonPath("$.zustand").value("PRUEFEN"))
				.andExpect(jsonPath("$.dateienGelesen").value(4))
				.andExpect(jsonPath("$.dateien[0].ergebnis").value("NICHT_LESBAR"))
				// Was die Bibliothek nicht liest, hat kein Format; was erst die Prüfung auslässt, schon.
				.andExpect(jsonPath("$.dateien[0].format").isEmpty())
				.andExpect(jsonPath("$.dateien[1].ergebnis").value("ANDERE_WAEHRUNG"))
				.andExpect(jsonPath("$.dateien[1].format").value("CSV"))
				.andExpect(jsonPath("$.dateien[2].ergebnis").value("UNBEKANNTES_FORMAT"))
				.andExpect(jsonPath("$.dateien[2].format").isEmpty())
				.andExpect(jsonPath("$.dateien[3].ergebnis").value("GELESEN"));
		assertThat(jdbc.sql("SELECT count(*) FROM kontoauszug WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(Long.class).single()).isOne();
		assertThat(ausgabe).contains("WARN").contains("Datei %s des Kontoimports %s ausgelassen (NICHT_LESBAR, Format "
				.formatted(kaputt, importId) + "unbekannt): Ein Betrag in Zeile 22 ist kein Betrag.");
		assertThat(ausgabe)
				.contains("ausgelassen (ANDERE_WAEHRUNG, Format CSV): Die Datei ist in USD, das Konto in EUR.")
				.doesNotContain(GIRO_IBAN);
	}

	/**
	 * LE-4: Eine Datei eines anderen Kontos bricht den ganzen Import ab, zurück zum Hochladen. Ist sie entfernt, liest
	 * der nächste Versuch nur, was noch fehlt.
	 */
	@Test
	void dateiEinesAnderenKontosBrichtAb() throws Exception {
		String eigene = hochladen("umsaetze.csv", datei(GIRO));
		String fremde = hochladen("tagesgeld.csv", datei(TAGESGELD_LEER));
		lesenStarten();

		lesejob.ausfuehren();

		abrufen()
				.andExpect(jsonPath("$.zustand").value("HOCHLADEN"))
				.andExpect(jsonPath("$.dateien[0].ergebnis").value("GELESEN"))
				.andExpect(jsonPath("$.dateien[1].ergebnis").value("ANDERES_KONTO"));

		mockMvc.perform(delete("/api/finanzen/importe/{id}/dateien/{dateiId}", importId, fremde).with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isNoContent());
		lesenStarten();
		lesejob.ausfuehren();

		abrufen().andExpect(jsonPath("$.zustand").value("PRUEFEN"));
		assertThat(leseversuche(eigene)).isOne();
	}

	/**
	 * Fertig, wenn: auch nach einem Neustart während des Lesens. Die erste Datei ist gelesen, die zweite noch nicht.
	 */
	@Test
	void liestNachEinemNeustartWeiter() throws Exception {
		String erste = hochladen("eins.csv", datei(GIRO));
		String zweite = hochladen("zwei.csv", datei(GIRO));
		lesenStarten();
		assertThat(lesevorgang.naechsteDateiLesen(auftrag())).isTrue();
		abrufen()
				.andExpect(jsonPath("$.zustand").value("LESEN"))
				.andExpect(jsonPath("$.dateienGelesen").value(1));

		// Der neue Prozess kennt nur, was in der Datenbank steht.
		assertThat(leseauftraege.faellige()).contains(auftrag());
		lesejob.ausfuehren();

		abrufen().andExpect(jsonPath("$.zustand").value("PRUEFEN")).andExpect(jsonPath("$.dateienGelesen").value(2));
		assertThat(leseversuche(erste)).isOne();
		assertThat(leseversuche(zweite)).isOne();
	}

	/**
	 * Stürzt das Backend beim Lesen einer Datei ab, ist der Versuch schon gezählt. Nach dem zweiten wird sie nicht mehr
	 * gelesen, sondern gilt als zu umfangreich: So hängt der Import nicht an einer Datei, die das Backend jedes Mal
	 * beendet, und der Nutzer erfährt, dass er sie aufteilen kann.
	 */
	@Test
	void dateiNachZweiAbstuerzenZuUmfangreich() throws Exception {
		String einmal = hochladen("einmal.csv", datei(GIRO));
		String zweimal = hochladen("zweimal.csv", datei(GIRO));
		lesenStarten();
		jdbc.sql("UPDATE kontoimport_datei SET leseversuche = 1 WHERE id = ?").param(UUID.fromString(einmal)).update();
		jdbc.sql("UPDATE kontoimport_datei SET leseversuche = 2 WHERE id = ?").param(UUID.fromString(zweimal)).update();

		lesejob.ausfuehren();

		abrufen()
				.andExpect(jsonPath("$.zustand").value("PRUEFEN"))
				.andExpect(jsonPath("$.dateien[0].ergebnis").value("GELESEN"))
				.andExpect(jsonPath("$.dateien[1].ergebnis").value("ZU_UMFANGREICH"));
		assertThat(leseversuche(einmal)).isEqualTo(2);
		assertThat(leseversuche(zweimal)).isEqualTo(2);
	}

	/**
	 * Scheitert ein Versuch nicht an einer Datei (hier: wer gestartet hat, sieht das Konto nicht mehr), folgt der
	 * nächste nach einer Pause; nach drei ist der Import fehlgeschlagen, und „Erneut versuchen“ startet neu.
	 */
	@Test
	void fehlversucheBisFehlgeschlagen() throws Exception {
		hochladen("umsaetze.csv", datei(GIRO));
		lesenStarten();
		jdbc.sql("UPDATE kontoimport SET gestartet_von = ? WHERE id = ?")
				.params(UUID.randomUUID(), UUID.fromString(importId)).update();

		lesejob.ausfuehren();

		assertThat(jdbc.sql("SELECT fehlversuche FROM kontoimport WHERE id = ?").param(UUID.fromString(importId))
				.query(Integer.class).single()).isOne();
		assertThat(leseauftraege.faellige()).doesNotContain(auftrag());
		abrufen().andExpect(jsonPath("$.zustand").value("LESEN"));

		jdbc.sql("UPDATE kontoimport SET fehlversuche = 2, naechster_versuch_am = NULL WHERE id = ?")
				.param(UUID.fromString(importId)).update();
		lesejob.ausfuehren();
		abrufen().andExpect(jsonPath("$.zustand").value("FEHLGESCHLAGEN"));

		lesenStarten();
		lesejob.ausfuehren();
		abrufen().andExpect(jsonPath("$.zustand").value("PRUEFEN"));
	}

	/** Verwirft der Nutzer, während gelesen wird, hat der Job nichts mehr zu tun. */
	@Test
	void verworfenerImportWirdNichtGelesen() throws Exception {
		hochladen("umsaetze.csv", datei(GIRO));
		lesenStarten();
		mockMvc.perform(delete("/api/finanzen/importe/{id}", importId).with(csrf()).with(haushalt.anmeldung()))
				.andExpect(status().isNoContent());

		assertThat(lesevorgang.naechsteDateiLesen(auftrag())).isFalse();
		lesejob.ausfuehren();

		assertThat(jdbc.sql("SELECT count(*) FROM kontoauszug WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(Long.class).single()).isZero();
	}

	/**
	 * Die Jobs laufen im Scheduler der Anwendung ({@code spring.task.scheduling.pool.size}). Liest der Job eine Datei
	 * bis ans Zeitlimit, laufen Datenexport und Verfall trotzdem. Hier blockiert eine Aufgabe statt des Lesens, die
	 * Jobs selbst laufen in Tests nicht im Takt.
	 */
	@Test
	void datenexportLaeuftWaehrendEineDateiGelesenWird() throws Exception {
		var freigabe = new CountDownLatch(1);
		var lesenLaeuft = new CountDownLatch(1);
		var exportGelaufen = new CountDownLatch(1);
		try {
			scheduler.schedule(() -> {
				lesenLaeuft.countDown();
				try {
					freigabe.await(10, TimeUnit.SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}, Instant.now());
			assertThat(lesenLaeuft.await(5, TimeUnit.SECONDS)).isTrue();

			scheduler.schedule(exportGelaufen::countDown, Instant.now());

			assertThat(exportGelaufen.await(5, TimeUnit.SECONDS)).isTrue();
		}
		finally {
			freigabe.countDown();
		}
	}

}
