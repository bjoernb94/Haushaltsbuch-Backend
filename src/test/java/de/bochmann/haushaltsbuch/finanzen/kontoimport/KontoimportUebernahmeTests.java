package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsuebernahme;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen.Testlesen;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.GIRO_IBAN;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.datei;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.giroMit;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoauszugdateien.giroOhneSaldo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Übernahme eines Imports über die Endpunkte (PR-7, PR-12, IL-4), mit echten Dateien der ING. Fertig, wenn: Nach der
 * Übernahme stimmen Kontostand, Stand und Labels mit der Vorschau überein, und ein Fehler mitten in der Übernahme
 * lässt Konto und Import unverändert.
 */
@IntegrationTest
class KontoimportUebernahmeTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private ApplicationContext kontext;

	@Autowired
	private Buchungsuebernahme buchungsuebernahme;

	@Autowired
	private EntityManager entityManager;

	private TestHaushalt haushalt;

	private String konto;

	private String importId;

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
		importId = importAnlegen();
	}

	private String importAnlegen() throws Exception {
		return JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten/{id}/importe", konto).with(csrf())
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

	private String vorschau() throws Exception {
		return mockMvc.perform(get("/api/finanzen/importe/{id}/vorschau", importId).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
	}

	/** @param entscheidungen die Felder nach {@code buchungsstand}, mit führendem Komma, oder leer */
	private ResultActions uebernehmen(TestHaushalt als, long buchungsstand, String entscheidungen) throws Exception {
		return mockMvc.perform(post("/api/finanzen/importe/{id}/uebernahme", importId).with(csrf())
				.with(als.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"buchungsstand\": %d%s}".formatted(buchungsstand, entscheidungen)));
	}

	private ResultActions uebernehmen(long buchungsstand) throws Exception {
		return uebernehmen(haushalt, buchungsstand, "");
	}

	private ResultActions kontoAbrufen() throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{id}", konto).with(haushalt.anmeldung()));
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

	private long anzahl(String tabelle) {
		return jdbc.sql("SELECT count(*) FROM " + tabelle + " WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(Long.class).single();
	}

	private long anzahlOhneHaushalt(String tabelle, String spalte, String join) {
		return jdbc.sql("SELECT count(*) FROM " + tabelle + " t JOIN " + join + " j ON t." + spalte
						+ " = j.id WHERE j.haushalt_id = ?")
				.param(haushalt.haushaltId())
				.query(Long.class).single();
	}

	private String importe() throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{id}/importe", konto).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
	}

	private long buchungsstand() {
		return jdbc.sql("SELECT buchungsstand FROM bankkonto WHERE id = ?").param(UUID.fromString(konto))
				.query(Long.class).single();
	}

	private String zustand() {
		return jdbc.sql("SELECT zustand FROM kontoimport WHERE id = ?").param(UUID.fromString(importId))
				.query(String.class).single();
	}

	/**
	 * PR-7: Erst die Übernahme speichert die Buchungen, danach steht das Konto so da, wie die Vorschau es gezeigt hat.
	 * Die Dateien und gelesenen Zeilen sind gelöscht, die Salden stehen am Konto, und IBAN und Währung bleiben gesperrt
	 * (KB-4, KB-8).
	 */
	@Test
	void kontoStehtDaWieInDerVorschau() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		String vorschau = vorschau();
		long stand = ((Number) JsonPath.read(vorschau, "$.buchungsstand")).longValue();

		uebernehmen(stand)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(importId))
				.andExpect(jsonPath("$.bankkontoId").value(konto))
				.andExpect(jsonPath("$.buchungen").value(8))
				.andExpect(jsonPath("$.ausgelassen").value(0))
				.andExpect(jsonPath("$.nurDubletten").value(0));

		kontoAbrufen()
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostand.wert").value((String) JsonPath.read(vorschau, "$.kontostandDanach")))
				.andExpect(jsonPath("$.stand").value((String) JsonPath.read(vorschau, "$.stand")))
				.andExpect(jsonPath("$.kontostandLautAuszug.datum").value("2026-11-28"))
				.andExpect(jsonPath("$.kontostandLautAuszug.betrag")
						.value((String) JsonPath.read(vorschau, "$.kontostandLautAuszug")))
				.andExpect(jsonPath("$.abweichungVomAuszug").value(nullValue()))
				.andExpect(jsonPath("$.buchungenVonHand").value(0))
				.andExpect(jsonPath("$.anzahlBuchungen").value(8))
				.andExpect(jsonPath("$.buchungsstand").value(stand + 1))
				.andExpect(jsonPath("$.offenerImport").value(nullValue()))
				.andExpect(jsonPath("$.abgedeckteZeitraeume", hasSize(1)))
				.andExpect(jsonPath("$.abgedeckteZeitraeume[0].von").value("2026-11-02"))
				.andExpect(jsonPath("$.abgedeckteZeitraeume[0].bis").value("2026-11-28"))
				.andExpect(jsonPath("$.eingegebenerKontostand").value(nullValue()))
				.andExpect(jsonPath("$.waehrungAenderbar").value(false))
				.andExpect(jsonPath("$.ibanAenderbar").value(false));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}/buchungen", konto).param("monat", "2026-11")
						.with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.monate", hasSize(1)))
				.andExpect(jsonPath("$.monate[0].buchungen", hasSize(9)))
				.andExpect(jsonPath("$.monate[0].buchungen[0].herkunft").value("IMPORT"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].kennzeichen").value(nullValue()))
				.andExpect(jsonPath("$.monate[0].buchungen[0].nameLautBank").value("Musterbank Depot"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].loeschbar").value(false))
				.andExpect(jsonPath("$.monate[0].buchungen[8].herkunft").value("ANFANGSBESTAND"))
				.andExpect(jsonPath("$.monate[0].buchungen[8].datum").value("2026-11-01"))
				.andExpect(jsonPath("$.monate[0].buchungen[8].betrag").value("250.00"));
		assertThat(zustand()).isEqualTo("UEBERNOMMEN");
		assertThat(anzahl("kontoimport_dateiinhalt")).isZero();
		assertThat(anzahlOhneHaushalt("kontoauszug_zeile", "kontoauszug_id", "kontoauszug")).isZero();
		assertThat(anzahlOhneHaushalt("buchung_kontoauszug", "buchung_id", "buchung")).isEqualTo(8);
		assertThat(jdbc.sql("SELECT art || ' ' || datum || ' ' || betrag || ' ' || quelle FROM bankkonto_saldo"
						+ " WHERE haushalt_id = ? ORDER BY datum")
				.param(haushalt.haushaltId()).query(String.class).list())
				.containsExactly("ANFANGSSALDO 2026-11-01 250.00 AUSZUG", "ENDSALDO 2026-11-28 1791.36 AUSZUG");
		assertThat(jdbc.sql("SELECT anfangssaldo IS NULL AND endsaldo IS NULL FROM kontoauszug WHERE haushalt_id = ?")
				.param(haushalt.haushaltId()).query(Boolean.class).single()).isTrue();
		mockMvc.perform(put("/api/finanzen/bankkonten/{id}", konto).with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"version": 0, "bankSchluessel": "ING", "bankName": null, "name": "Haushaltskonto",
								 "kontotyp": "GIROKONTO", "waehrung": "USD", "iban": "%s", "zinssatz": null,
								 "kontostand": null}
								""".formatted(Testibans.deutsch(Testibans.ING, 42L))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[?(@.feld == 'waehrung')].code").value("NichtAenderbar"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'iban')].code").value("NichtAenderbar"));
	}

	/** Nach der Übernahme ändert sich der Import nicht mehr; ein neuer lässt sich anlegen (LE-5). */
	@Test
	void uebernommenerImportBleibt() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		uebernehmen(buchungsstand()).andExpect(status().isOk());

		uebernehmen(buchungsstand())
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NICHT_AENDERBAR"));
		assertThat(anzahl("buchung")).isEqualTo(8);
		importAnlegen();
	}

	/** Ein Eintrag {@code null} in einer Liste ist ein Feldfehler, keine 500. */
	@Test
	void leererEintragAbgelehnt() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		uebernehmen(haushalt, buchungsstand(), """
				, "nichtGefunden": [null]""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("nichtGefunden[0]"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));

		assertThat(zustand()).isEqualTo("PRUEFEN");
	}

	/**
	 * PR-12: Hat sich das Konto seit der Vorschau geändert, wird nichts übernommen; die mitgeschickten Entscheidungen
	 * bleiben, damit die neue Vorschau sie zeigt.
	 */
	@Test
	void veralteteVorschauUebernimmtNichts() throws Exception {
		String kiosk = buchungVonHand("3.33", "2026-11-15", "Kiosk", null, "250.00");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		long stand = buchungsstand();
		buchungVonHand("1.00", "2026-11-20", "Kaffee", null, null);

		uebernehmen(haushalt, stand, """
				, "nichtGefunden": [{"buchungId": "%s", "auswahl": "LOESCHEN"}]""".formatted(kiosk))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("VORSCHAU_VERALTET"));

		assertThat(zustand()).isEqualTo("PRUEFEN");
		assertThat(anzahl("buchung")).isEqualTo(2);
		assertThat(anzahl("kontoimport_dateiinhalt")).isOne();
		assertThat(JsonPath.<String>read(vorschau(), "$.nichtGefunden[0].auswahl")).isEqualTo("LOESCHEN");
	}

	/**
	 * PR-12: Übernahme und Buchung von Hand auf demselben Konto zur selben Zeit warten aufeinander, ohne Deadlock.
	 * Welche zuerst die Sperre bekommt, bestimmt der Test nicht; beide Ausgänge sind richtig. Entweder ist die
	 * Übernahme gespeichert und die Buchung kommt danach, oder die Buchung kam vorher und die Übernahme scheitert mit
	 * {@code VORSCHAU_VERALTET}. Eine Übernahme mit veralteter Vorschau gibt es nie.
	 */
	@Test
	void gleichzeitigeUebernahmeUndBuchungNacheinander() throws Exception {
		String kiosk = buchungVonHand("3.33", "2026-11-15", "Kiosk", null, "250.00");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		long stand = buchungsstand();
		CountDownLatch bereit = new CountDownLatch(2);
		CountDownLatch los = new CountDownLatch(1);
		ExecutorService threads = Executors.newFixedThreadPool(2);
		MvcResult uebernahme;
		String kaffee;
		try {
			Future<MvcResult> uebernehmen = threads.submit(() -> {
				bereit.countDown();
				los.await();
				return uebernehmen(haushalt, stand, """
						, "nichtGefunden": [{"buchungId": "%s", "auswahl": "LOESCHEN"}]""".formatted(kiosk))
						.andReturn();
			});
			Future<String> buchen = threads.submit(() -> {
				bereit.countDown();
				los.await();
				return buchungVonHand("1.00", "2026-11-20", "Kaffee", null, null);
			});
			assertThat(bereit.await(10, TimeUnit.SECONDS)).isTrue();
			los.countDown();
			uebernahme = uebernehmen.get(30, TimeUnit.SECONDS);
			kaffee = buchen.get(30, TimeUnit.SECONDS);
		}
		finally {
			threads.shutdownNow();
		}

		assertThat(jdbc.sql("SELECT count(*) FROM buchung WHERE id = ?").param(UUID.fromString(kaffee))
				.query(Long.class).single()).isOne();
		int status = uebernahme.getResponse().getStatus();
		if (status == 200) {
			assertThat(zustand()).isEqualTo("UEBERNOMMEN");
			assertThat(anzahl("buchung")).isEqualTo(9);
			assertThat(buchungsstand()).isEqualTo(stand + 2);
		}
		else if (status == 409) {
			assertThat(JsonPath.<String>read(uebernahme.getResponse().getContentAsString(), "$.code"))
					.isEqualTo("VORSCHAU_VERALTET");
			assertThat(zustand()).isEqualTo("PRUEFEN");
			assertThat(anzahl("buchung")).isEqualTo(2);
			assertThat(anzahl("kontoimport_dateiinhalt")).isOne();
			assertThat(buchungsstand()).isEqualTo(stand + 1);
		}
		else {
			fail("Übernahme mit Status %d: %s", status, uebernahme.getResponse().getContentAsString());
		}
	}

	/**
	 * Wie {@link #gleichzeitigeUebernahmeUndBuchungNacheinander}, aber mit fester Reihenfolge: Die Buchung von Hand
	 * kommt, während die Übernahme das Konto gesperrt hält. Sie wartet, bis die Übernahme gespeichert ist, und kommt
	 * danach. Ohne den Spy wäre die Buchung meist schneller als die Übernahme, und dieser Fall käme nie dran.
	 */
	@Test
	void buchungWartetAufDieUebernahme() throws Exception {
		String kiosk = buchungVonHand("3.33", "2026-11-15", "Kiosk", null, "250.00");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		long stand = buchungsstand();
		ExecutorService thread = Executors.newSingleThreadExecutor();
		try {
			List<Future<String>> buchung = new ArrayList<>();
			doAnswer(aufruf -> {
				buchung.add(thread.submit(() -> buchungVonHand("1.00", "2026-11-20", "Kaffee", null, null)));
				aufSperreWarten();
				return aufruf.callRealMethod();
			}).when(AopTestUtils.<Buchungsuebernahme>getUltimateTargetObject(buchungsuebernahme))
					.uebernehmen(any(), any());

			uebernehmen(haushalt, stand, """
					, "nichtGefunden": [{"buchungId": "%s", "auswahl": "LOESCHEN"}]""".formatted(kiosk))
					.andExpect(status().isOk());

			buchung.getFirst().get(30, TimeUnit.SECONDS);
		}
		finally {
			thread.shutdownNow();
		}
		assertThat(zustand()).isEqualTo("UEBERNOMMEN");
		assertThat(anzahl("buchung")).isEqualTo(9);
		assertThat(buchungsstand()).isEqualTo(stand + 2);
	}

	/** Bis eine andere Verbindung auf eine Sperre wartet, hier die Buchung auf die Zeile des Kontos. */
	private void aufSperreWarten() throws InterruptedException {
		long bis = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (jdbc.sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()"
						+ " AND wait_event_type = 'Lock'")
				.query(Long.class).single() == 0) {
			if (System.nanoTime() > bis) {
				fail("The booking does not wait for the lock of the account.");
			}
			Thread.sleep(20);
		}
	}

	/**
	 * KS-11: „Beim Import löschen“ löscht die Buchung von Hand mit der Übernahme. Der Kontostand vor der ersten
	 * Buchung zählt nicht mehr, weil der Saldo des Auszugs ihn ersetzt (KS-12); gespeichert bleibt er für das Löschen
	 * des Imports (ADR 0053).
	 */
	@Test
	void nichtGefundeneBuchungWirdGeloescht() throws Exception {
		String kiosk = buchungVonHand("3.33", "2026-11-15", "Kiosk", null, "250.00");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		uebernehmen(haushalt, buchungsstand(), """
				, "nichtGefunden": [{"buchungId": "%s", "auswahl": "LOESCHEN"}]""".formatted(kiosk))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buchungen").value(8));

		assertThat(jdbc.sql("SELECT count(*) FROM buchung WHERE id = ?").param(UUID.fromString(kiosk))
				.query(Long.class).single()).isZero();
		assertThat(anzahl("buchung")).isEqualTo(8);
		assertThat(jdbc.sql("SELECT count(*) FROM bankkonto_saldo WHERE haushalt_id = ? AND quelle = 'EINGABE'")
				.param(haushalt.haushaltId()).query(Long.class).single()).isOne();
		kontoAbrufen()
				.andExpect(jsonPath("$.kontostand.wert").value("1791.36"))
				.andExpect(jsonPath("$.eingegebenerKontostand").value(nullValue()));
	}

	/**
	 * KS-9: Behaltene Buchungen von Hand, die nicht im Auszug stehen, und solche nach dem Stand trennen den Kontostand
	 * vom Kontostand laut Auszug; zusammen ergeben sie den Unterschied.
	 */
	@Test
	void abweichungVomAuszugNenntDieBuchungenVonHand() throws Exception {
		String kiosk = buchungVonHand("3.33", "2026-11-15", "Kiosk", null, "250.00");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		uebernehmen(haushalt, buchungsstand(), """
				, "nichtGefunden": [{"buchungId": "%s", "auswahl": "BEHALTEN"}]""".formatted(kiosk))
				.andExpect(status().isOk());
		buchungVonHand("1.00", "2026-11-30", "Kaffee", null, null);

		kontoAbrufen()
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostand.wert").value("1787.03"))
				.andExpect(jsonPath("$.kontostandLautAuszug.betrag").value("1791.36"))
				.andExpect(jsonPath("$.abweichungVomAuszug.nichtImAuszug").value("-3.33"))
				.andExpect(jsonPath("$.abweichungVomAuszug.vonHandNachStand").value("-1.00"))
				.andExpect(jsonPath("$.buchungenVonHand").value(1));
	}

	/**
	 * IL-4, PR-4: Eine Buchung von Hand, die mit einer aus dem Auszug zusammengeführt wird, behält ihren Namen,
	 * übernimmt Tag und Text des Auszugs und steht danach im Auszug; Tag und Verwendungszweck von Hand bleiben
	 * gespeichert.
	 */
	@Test
	void zusammengefuehrteBuchungBehaeltIhreAngaben() throws Exception {
		String strom = buchungVonHand("85.00", "2026-11-03", "Strom", "Abschlag", "250.00");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		String vorschau = vorschau();
		assertThat(JsonPath.<Integer>read(vorschau, "$.neueBuchungen")).isEqualTo(7);

		uebernehmen(buchungsstand())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buchungen").value(7));

		Map<String, Object> buchung = jdbc.sql("SELECT * FROM buchung WHERE id = ?").param(UUID.fromString(strom))
				.query().singleRow();
		assertThat(buchung).containsEntry("herkunft", "IMPORT")
				.containsEntry("name", "Strom")
				.containsEntry("name_laut_bank", "Stadtwerke Musterstadt GmbH")
				.containsEntry("verwendungszweck", "Abschlag Strom Vertrag 4711")
				.containsEntry("urspruenglicher_verwendungszweck", "Abschlag")
				.containsEntry("buchungstext", "Lastschrift");
		assertThat(buchung.get("datum").toString()).isEqualTo("2026-11-02");
		assertThat(buchung.get("urspruengliches_datum").toString()).isEqualTo("2026-11-03");
		assertThat(jdbc.sql("SELECT count(*) FROM buchung_kontoauszug WHERE buchung_id = ?")
				.param(UUID.fromString(strom)).query(Long.class).single()).isOne();
		assertThat(anzahl("buchung")).isEqualTo(8);
		kontoAbrufen()
				.andExpect(jsonPath("$.kontostand.wert").value((String) JsonPath.read(vorschau, "$.kontostandDanach")))
				.andExpect(jsonPath("$.buchungenVonHand").value(0));
	}

	/**
	 * #352: „Beide behalten“ bei einer Dublette einer Buchung von Hand hat über sie schon entschieden. Sie steht nicht
	 * unter „nicht gefunden“, ein gespeichertes „Beim Import löschen“ wirkt nicht, und nach der Übernahme stehen beide
	 * im Konto; den Unterschied zum Auszug nennt {@code weitereVonHand}.
	 */
	@Test
	void beideBehaltenFragtNichtNochEinmalNachDerBuchungVonHand() throws Exception {
		String strom = buchungVonHand("85.00", "2026-11-03", "Strom", "Abschlag", "250.00");
		String datei = hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		String dubletten = mockMvc.perform(get("/api/finanzen/importe/{id}/vorschau/dateien/{dateiId}/dubletten",
						importId, datei).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertThat(JsonPath.<String>read(dubletten, "$.dubletten[0].gegenstueck.buchungId")).isEqualTo(strom);
		int position = JsonPath.read(dubletten, "$.dubletten[0].position");
		String entscheidungen = """
				"dateien": [{"dateiId": "%s", "auswahl": "ZUSAMMENFUEHREN",
				             "einzeln": [{"position": %d, "auswahl": "BEIDE_BEHALTEN"}]}],
				"nichtGefunden": [{"buchungId": "%s", "auswahl": "LOESCHEN"}]""".formatted(datei, position, strom);
		mockMvc.perform(put("/api/finanzen/importe/{id}/entscheidungen", importId).with(csrf())
						.with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{" + entscheidungen + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nichtGefunden").isEmpty())
				.andExpect(jsonPath("$.abweichungVomAuszug.betrag").value("-85.00"))
				.andExpect(jsonPath("$.abweichungVomAuszug.weitereVonHand").value(1));
		String vorschau = vorschau();

		uebernehmen(haushalt, buchungsstand(), ", " + entscheidungen)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buchungen").value(8));

		assertThat(jdbc.sql("SELECT herkunft FROM buchung WHERE id = ?").param(UUID.fromString(strom))
				.query(String.class).single()).isEqualTo("VON_HAND");
		assertThat(anzahl("buchung")).isEqualTo(9);
		kontoAbrufen()
				.andExpect(jsonPath("$.kontostand.wert").value((String) JsonPath.read(vorschau, "$.kontostandDanach")));
	}

	/** KS-3: Eine offene Kontostand-Frage ist ein Feldfehler, kein halber Import. */
	@Test
	void offeneKontostandFrageIstFeldfehler() throws Exception {
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		lesen();

		uebernehmen(buchungsstand())
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("kontostandBetrag"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
		assertThat(zustand()).isEqualTo("PRUEFEN");
		assertThat(anzahl("buchung")).isZero();

		uebernehmen(haushalt, buchungsstand(), ", \"kontostandBetrag\": \"1791.36\"")
				.andExpect(status().isOk());
		kontoAbrufen()
				.andExpect(jsonPath("$.kontostand.wert").value("1791.36"))
				.andExpect(jsonPath("$.eingegebenerKontostand.datum").value("2026-11-28"))
				.andExpect(jsonPath("$.eingegebenerKontostand.betrag").value("1791.36"));
		assertThat(jdbc.sql("SELECT art || ' ' || quelle || ' ' || (kontoauszug_id IS NOT NULL) FROM bankkonto_saldo"
						+ " WHERE haushalt_id = ?")
				.param(haushalt.haushaltId()).query(String.class).list())
				.containsExactly("ENDSALDO EINGABE true");
	}

	/**
	 * KB-7: Ein beim Import eingegebener Kontostand lässt sich in „Konto bearbeiten“ korrigieren, solange er der
	 * neueste Saldo ist; der Tag bleibt.
	 */
	@Test
	void eingegebenerKontostandLaesstSichKorrigieren() throws Exception {
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		lesen();
		uebernehmen(haushalt, buchungsstand(), ", \"kontostandBetrag\": \"1791.36\"").andExpect(status().isOk());

		mockMvc.perform(put("/api/finanzen/bankkonten/{id}", konto).with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"version": 0, "bankSchluessel": "ING", "bankName": null, "name": "Haushaltskonto",
								 "kontotyp": "GIROKONTO", "waehrung": "EUR", "iban": "%s", "zinssatz": null,
								 "kontostand": "1800.00"}
								""".formatted(GIRO_IBAN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostand.wert").value("1800.00"))
				.andExpect(jsonPath("$.eingegebenerKontostand.datum").value("2026-11-28"))
				.andExpect(jsonPath("$.eingegebenerKontostand.betrag").value("1800.00"));
	}

	/** PR-11: Eine Datei aus lauter Dubletten bleibt ausgelassen; ihr Auszug zählt nicht, ihr Name bleibt am Import. */
	@Test
	void dateiAusLauterDublettenBleibtAusgelassen() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		hochladen("Umsatzanzeige_Kopie.csv", datei(GIRO));
		lesen();

		uebernehmen(buchungsstand())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buchungen").value(8))
				.andExpect(jsonPath("$.nurDubletten").value(1));

		assertThat(anzahl("kontoauszug")).isOne();
		assertThat(anzahl("kontoimport_datei")).isEqualTo(2);
		assertThat(anzahlOhneHaushalt("buchung_kontoauszug", "buchung_id", "buchung")).isEqualTo(8);
	}

	/**
	 * Mit „Beide behalten“ für eine Dublette einer anderen Datei kommen beide Buchungen ins Konto; zusammengeführt
	 * steht eine Buchung in beiden Auszügen.
	 */
	@Test
	void dubletteEinerAnderenDateiStehtInBeidenAuszuegen() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		String zweite = hochladen("Umsatzanzeige_Kopie.csv", datei(GIRO));
		lesen();

		uebernehmen(haushalt, buchungsstand(), """
				, "dateien": [{"dateiId": "%s", "auswahl": "ZUSAMMENFUEHREN",
				               "einzeln": [{"position": 0, "auswahl": "BEIDE_BEHALTEN"}]}]""".formatted(zweite))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buchungen").value(9))
				.andExpect(jsonPath("$.nurDubletten").value(0));

		assertThat(anzahl("kontoauszug")).isEqualTo(2);
		assertThat(anzahl("buchung")).isEqualTo(9);
		assertThat(anzahlOhneHaushalt("buchung_kontoauszug", "buchung_id", "buchung")).isEqualTo(8 + 1 + 7);
	}

	/**
	 * #412: Buchungstext und Referenz aus der CSV stehen an der Buchung und in der Liste; Mandat und IBAN der
	 * Gegenseite nennt die CSV der ING nicht.
	 */
	@Test
	void angabenDerBankStehenAnDenBuchungen() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		uebernehmen(buchungsstand()).andExpect(status().isOk());

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}/buchungen", konto).param("monat", "2026-11")
						.with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.monate[0].buchungen[5].betrag").value("1249.99"))
				.andExpect(jsonPath("$.monate[0].buchungen[5].buchungstext").value("Lastschrift"))
				.andExpect(jsonPath("$.monate[0].buchungen[5].mandat").value(nullValue()))
				.andExpect(jsonPath("$.monate[0].buchungen[5].referenz").value("1000000000001"))
				.andExpect(jsonPath("$.monate[0].buchungen[5].gegenIban").value(nullValue()))
				.andExpect(jsonPath("$.monate[0].buchungen[0].buchungstext").value("Wertpapierkauf"))
				.andExpect(jsonPath("$.monate[0].buchungen[0].referenz").value(nullValue()))
				.andExpect(jsonPath("$.monate[0].buchungen[8].herkunft").value("ANFANGSBESTAND"))
				.andExpect(jsonPath("$.monate[0].buchungen[8].buchungstext").value(nullValue()));
	}

	/**
	 * #412: Die zweite Datei besteht nur aus Dubletten und ist ausgelassen, ergänzt aber die Referenz, die der ersten
	 * fehlt; was die erste nennt, bleibt.
	 */
	@Test
	void ausgelasseneDateiErgaenztAngabenDerBank() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		hochladen("Umsatzanzeige_mit_Referenz.csv", giroMit("Abschlag Strom Vertrag 4711;;",
				"Abschlag Strom Vertrag 4711;REF-STROM;"));
		lesen();

		uebernehmen(buchungsstand())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buchungen").value(8))
				.andExpect(jsonPath("$.nurDubletten").value(1));

		assertThat(jdbc.sql("SELECT referenz FROM buchung WHERE haushalt_id = ? AND referenz IS NOT NULL"
						+ " ORDER BY referenz")
				.param(haushalt.haushaltId()).query(String.class).list())
				.containsExactly("1000000000001", "REF-STROM");
		assertThat(anzahl("kontoauszug")).isOne();
	}

	/**
	 * Fertig, wenn (#412): Die Zeilen eines offenen Imports von vor V31 haben keine Angaben der Bank; er lässt sich
	 * trotzdem prüfen und übernehmen.
	 */
	@Test
	void offenerImportOhneAngabenDerBankLaesstSichUebernehmen() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		jdbc.sql("UPDATE kontoauszug_zeile SET buchungstext = NULL, mandat = NULL, referenz = NULL, gegen_iban = NULL"
						+ " WHERE kontoauszug_id IN (SELECT id FROM kontoauszug WHERE haushalt_id = ?)")
				.param(haushalt.haushaltId()).update();
		long stand = ((Number) JsonPath.read(vorschau(), "$.buchungsstand")).longValue();

		uebernehmen(stand)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.buchungen").value(8));

		assertThat(jdbc.sql("SELECT count(*) FROM buchung WHERE haushalt_id = ? AND (buchungstext IS NOT NULL"
						+ " OR referenz IS NOT NULL)")
				.param(haushalt.haushaltId()).query(Long.class).single()).isZero();
	}

	/**
	 * Fertig, wenn (#413): Derselbe Auszug zum zweiten Mal bringt keine neue Buchung, vervollständigt aber die Angaben
	 * der Bank, die den Buchungen von vor V31 fehlen, aus beiden Dateien des Imports, auch ausgelassen. Kontostand und
	 * Stand bleiben, der Import ist danach gelöscht, und die Liste der Importe ist unverändert. Zum dritten Mal:
	 * {@code KEINE_NEUEN_BUCHUNGEN}.
	 */
	@Test
	void alterAuszugVervollstaendigtAngabenDerBank() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		String ersterImport = importId;
		uebernehmen(buchungsstand()).andExpect(status().isOk());
		jdbc.sql("UPDATE buchung SET buchungstext = NULL, mandat = NULL, referenz = NULL, gegen_iban = NULL"
				+ " WHERE haushalt_id = ?").param(haushalt.haushaltId()).update();
		String kontoVorher = kontoAbrufen().andReturn().getResponse().getContentAsString();
		String importeVorher = importe();
		long stand = buchungsstand();

		importId = importAnlegen();
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		hochladen("Umsatzanzeige_mit_Referenz.csv", giroMit("Abschlag Strom Vertrag 4711;;",
				"Abschlag Strom Vertrag 4711;REF-STROM;"));
		lesen();
		String vorschau = vorschau();
		assertThat(JsonPath.<Integer>read(vorschau, "$.neueBuchungen")).isZero();
		assertThat(JsonPath.<Integer>read(vorschau, "$.vervollstaendigteBuchungen")).isEqualTo(8);
		assertThat(JsonPath.<Object>read(vorschau, "$.kontostand")).isNull();

		uebernehmen(stand)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(nullValue()))
				.andExpect(jsonPath("$.bankkontoId").value(konto))
				.andExpect(jsonPath("$.buchungen").value(0))
				.andExpect(jsonPath("$.vervollstaendigteBuchungen").value(8))
				.andExpect(jsonPath("$.nurDubletten").value(2));

		assertThat(jdbc.sql("SELECT referenz FROM buchung WHERE haushalt_id = ? AND referenz IS NOT NULL"
						+ " ORDER BY referenz")
				.param(haushalt.haushaltId()).query(String.class).list())
				.containsExactly("1000000000001", "REF-STROM");
		assertThat(jdbc.sql("SELECT count(*) FROM buchung WHERE haushalt_id = ? AND buchungstext IS NOT NULL")
				.param(haushalt.haushaltId()).query(Long.class).single()).isEqualTo(8);
		String kontoNachher = kontoAbrufen().andReturn().getResponse().getContentAsString();
		for (String feld : List.of("$.kontostand.wert", "$.stand", "$.kontostandLautAuszug", "$.abgedeckteZeitraeume",
				"$.anzahlBuchungen")) {
			assertThat(JsonPath.<Object>read(kontoNachher, feld)).as(feld)
					.isEqualTo(JsonPath.read(kontoVorher, feld));
		}
		assertThat(buchungsstand()).isEqualTo(stand + 1);
		assertThat(importe()).isEqualTo(importeVorher);
		assertThat(JsonPath.<List<String>>read(importeVorher, "$[*].id")).containsExactly(ersterImport);
		assertThat(jdbc.sql("SELECT count(*) FROM kontoimport WHERE id = ?").param(UUID.fromString(importId))
				.query(Long.class).single()).isZero();
		assertThat(anzahl("kontoauszug")).isOne();
		assertThat(anzahl("kontoimport_datei")).isOne();
		assertThat(anzahl("kontoimport_dateiinhalt")).isZero();
		assertThat(anzahlOhneHaushalt("buchung_kontoauszug", "buchung_id", "buchung")).isEqualTo(8);

		importId = importAnlegen();
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		assertThat(JsonPath.<Integer>read(vorschau(), "$.vervollstaendigteBuchungen")).isZero();
		uebernehmen(buchungsstand())
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KEINE_NEUEN_BUCHUNGEN"));
	}

	/**
	 * #413: Bringt ein Import keine Buchung, zählt auch eine Datei aus lauter Dubletten nicht, die der Nutzer nicht
	 * auslässt; ihr Zeitraum und Saldo fehlen in der Vorschau, und die Übernahme löscht den Import.
	 */
	@Test
	void nichtAusgelasseneDateiZaehltOhneNeueBuchungenNicht() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		uebernehmen(buchungsstand()).andExpect(status().isOk());
		jdbc.sql("UPDATE buchung SET referenz = NULL WHERE haushalt_id = ?").param(haushalt.haushaltId()).update();
		importId = importAnlegen();
		String datei = hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		uebernehmen(haushalt, buchungsstand(), """
				, "dateien": [{"dateiId": "%s", "auswahl": "ZUSAMMENFUEHREN", "einzeln": []}]""".formatted(datei))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(nullValue()))
				.andExpect(jsonPath("$.vervollstaendigteBuchungen").value(1))
				.andExpect(jsonPath("$.nurDubletten").value(0));

		assertThat(anzahl("kontoauszug")).isOne();
		assertThat(anzahlOhneHaushalt("buchung_kontoauszug", "buchung_id", "buchung")).isEqualTo(8);
	}

	/**
	 * PR-14 (#413): Führt ein Import nur Buchungen von Hand zusammen, bringt er sie in einen Auszug und lässt sich
	 * übernehmen, auch ohne neue Buchung.
	 */
	@Test
	void nurZusammengefuehrteBuchungenLassenSichUebernehmen() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		uebernehmen(buchungsstand()).andExpect(status().isOk());
		jdbc.sql("DELETE FROM buchung WHERE haushalt_id = ? AND betrag = -1249.99").param(haushalt.haushaltId())
				.update();
		buchungVonHand("1249.99", "2026-11-20", "Miete", null, null);
		importId = importAnlegen();
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		uebernehmen(buchungsstand())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(importId))
				.andExpect(jsonPath("$.buchungen").value(0));

		assertThat(zustand()).isEqualTo("UEBERNOMMEN");
		assertThat(jdbc.sql("SELECT herkunft FROM buchung WHERE haushalt_id = ? AND betrag = -1249.99")
				.param(haushalt.haushaltId()).query(String.class).single()).isEqualTo("IMPORT");
	}

	/** PR-14: Ohne neue Buchung lässt sich nichts übernehmen; die Salden des ersten Imports gelten weiter. */
	@Test
	void ohneNeueBuchungenKeineUebernahme() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		uebernehmen(buchungsstand()).andExpect(status().isOk());
		importId = importAnlegen();
		hochladen("Umsatzanzeige.csv", giroOhneSaldo());
		lesen();
		assertThat(JsonPath.<Object>read(vorschau(), "$.kontostand")).isNull();

		uebernehmen(buchungsstand())
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KEINE_NEUEN_BUCHUNGEN"));
		assertThat(zustand()).isEqualTo("PRUEFEN");
	}

	/**
	 * Fertig, wenn: Ein Fehler mitten in der Übernahme lässt Konto und Import unverändert. Hier verletzt der Endsaldo
	 * eine Regel der Datenbank, nachdem die Buchungen schon geschrieben sind.
	 */
	@Test
	void fehlerMittenInDerUebernahmeAendertNichts() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		UUID auszug = jdbc.sql("SELECT id FROM kontoauszug WHERE haushalt_id = ?").param(haushalt.haushaltId())
				.query(UUID.class).single();
		jdbc.sql("""
						INSERT INTO bankkonto_saldo (id, haushalt_id, bankkonto_id, kontoauszug_id, art, datum, betrag, quelle,
						    version, angelegt_am, geaendert_am)
						VALUES (gen_random_uuid(), ?, ?, ?, 'ENDSALDO', ?, 1, 'AUSZUG', 0, now(), now())""")
				.params(haushalt.haushaltId(), UUID.fromString(konto), auszug, LocalDate.of(2026, 11, 28))
				.update();
		long stand = buchungsstand();

		int status = uebernehmen(stand).andReturn().getResponse().getStatus();

		assertThat(status).isGreaterThanOrEqualTo(400);
		assertThat(zustand()).isEqualTo("PRUEFEN");
		assertThat(anzahl("buchung")).isZero();
		assertThat(anzahl("bankkonto_saldo")).isOne();
		assertThat(anzahl("kontoimport_dateiinhalt")).isOne();
		assertThat(anzahlOhneHaushalt("kontoauszug_zeile", "kontoauszug_id", "kontoauszug")).isEqualTo(8);
		assertThat(buchungsstand()).isEqualTo(stand);
	}

	/**
	 * Fertig, wenn: Auch ein Feldfehler, nachdem die Buchungen schon in der Datenbank stehen, rollt die ganze Übernahme
	 * zurück; nur die mitgeschickten Entscheidungen bleiben gespeichert. Der Fehler kommt hier vom Spy, sonst etwa von
	 * einer Aggregatregel der Buchung.
	 */
	@Test
	void feldfehlerNachDenBuchungenAendertNurDieEntscheidungen() throws Exception {
		String kiosk = buchungVonHand("3.33", "2026-11-15", "Kiosk", null, "250.00");
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		long salden = anzahl("bankkonto_saldo");
		long stand = buchungsstand();
		doAnswer(aufruf -> {
			aufruf.callRealMethod();
			entityManager.flush();
			throw new UngueltigeEingabeException(List.of(new Verstoss("name", "NotNull")), "Test after the bookings.");
		}).when(AopTestUtils.<Buchungsuebernahme>getUltimateTargetObject(buchungsuebernahme)).uebernehmen(any(), any());

		uebernehmen(haushalt, stand, """
				, "nichtGefunden": [{"buchungId": "%s", "auswahl": "LOESCHEN"}]""".formatted(kiosk))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"));

		assertThat(zustand()).isEqualTo("PRUEFEN");
		assertThat(anzahl("buchung")).isOne();
		assertThat(anzahl("bankkonto_saldo")).isEqualTo(salden);
		assertThat(anzahl("kontoimport_dateiinhalt")).isOne();
		assertThat(buchungsstand()).isEqualTo(stand);
		assertThat(JsonPath.<String>read(vorschau(), "$.nichtGefunden[0].auswahl")).isEqualTo("LOESCHEN");
	}

	@Test
	void buchungsstandIstPflicht() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();

		mockMvc.perform(post("/api/finanzen/importe/{id}/uebernahme", importId).with(csrf())
						.with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"buchungsstand\": null}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("buchungsstand"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
		assertThat(zustand()).isEqualTo("PRUEFEN");
	}

	@Test
	void importEinesAnderenHaushaltsNichtGefunden() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		uebernehmen(fremder, buchungsstand(), "")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		assertThat(zustand()).isEqualTo("PRUEFEN");
	}

	/** HR-3: Ein sichtbares Konto eines anderen Mitglieds lässt sich nur ansehen. */
	@Test
	void sichtbaresKontoEinesAnderenMitgliedsNurFuerInhaber() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		var anderes = haushalt.weiteresMitglied(jdbc);
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(konto))
				.update();

		uebernehmen(anderes, buchungsstand(), "")
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		assertThat(zustand()).isEqualTo("PRUEFEN");
	}

	/** Einen Import auf dem privaten Konto eines anderen Mitglieds gibt es für den Nutzer nicht. */
	@Test
	void importAufPrivatemKontoEinesAnderenMitgliedsNichtGefunden() throws Exception {
		hochladen("Umsatzanzeige.csv", datei(GIRO));
		lesen();
		var anderes = haushalt.weiteresMitglied(jdbc);
		long stand = buchungsstand();

		uebernehmen(anderes, stand, "")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		assertThat(zustand()).isEqualTo("PRUEFEN");
		assertThat(anzahl("buchung")).isZero();
		assertThat(buchungsstand()).isEqualTo(stand);
	}

}
