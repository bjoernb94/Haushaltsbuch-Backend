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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Kategorien löschen, benutzte mit Ersatzkategorie (KT-8, KT-9, HK-5), über {@code DELETE /api/kategorien/{id}}. */
@IntegrationTest
class KategorieLoeschungTests {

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
	void unbenutzteKategorieOhneErsatzGeloescht() throws Exception {
		UUID garten = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Garten");

		loeschen(haushalt, garten, 0, null).andExpect(status().isNoContent());

		assertThat(vorhanden(garten)).isFalse();
		mockMvc.perform(get("/api/kategorien").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[*].id").value(not(hasItem(garten.toString()))));
		loeschen(haushalt, garten, 0, null)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	@Test
	void benutzteKategorieOhneErsatzWirdVerwendet() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		vertragAnlegen(versicherung).andExpect(status().isCreated());

		loeschen(haushalt, versicherung, 0, null)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("WIRD_VERWENDET"));

		assertThat(vorhanden(versicherung)).isTrue();
	}

	/** Alle Verträge wechseln zum Ersatz und bekommen eine neue {@code version}; ein offenes Formular ist veraltet. */
	@Test
	void mitErsatzWechselnAlleVertraege() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		UUID sonstiges = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.SONSTIGES);
		UUID wohnen = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.WOHNEN);
		UUID erster = id(vertragAnlegen(versicherung));
		UUID zweiter = id(vertragAnlegen(versicherung));
		UUID anderer = id(vertragAnlegen(wohnen));

		loeschen(haushalt, versicherung, 0, sonstiges).andExpect(status().isNoContent());

		assertThat(vorhanden(versicherung)).isFalse();
		mockMvc.perform(get("/api/vertraege/{id}", erster).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.kategorie.id").value(sonstiges.toString()))
				.andExpect(jsonPath("$.version").value(1));
		assertThat(kategorieDesVertrags(zweiter)).isEqualTo(sonstiges);
		assertThat(kategorieDesVertrags(anderer)).isEqualTo(wohnen);
		assertThat(versionDesVertrags(anderer)).isZero();
		mockMvc.perform(put("/api/vertraege/{id}", erster).with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(vertrag(versicherung).replaceFirst("\\{", "{\"version\": 0, \"unterbrechungIds\": [], ")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	/** Der Ersatz gilt auch für Verträge, die ein anderes Mitglied angelegt hat (HK-5). */
	@Test
	void ersatzGiltFuerDenGanzenHaushalt() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		UUID sonstiges = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.SONSTIGES);
		UUID vertrag = id(vertragAnlegen(versicherung));
		var weiteres = haushalt.weiteresMitglied(jdbc);

		loeschen(weiteres, versicherung, 0, sonstiges).andExpect(status().isNoContent());

		assertThat(kategorieDesVertrags(vertrag)).isEqualTo(sonstiges);
	}

	/** Unbekannt, fremd oder ausgeblendet: {@code Unbekannt}; geprüft wird auch bei einer unbenutzten Kategorie. */
	@Test
	void ersatzMussBekanntUndSichtbarSein() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		UUID vertrag = id(vertragAnlegen(versicherung));
		UUID fremde = TestKategorien.eigene(jdbc,
				TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT).haushaltId(), "Fremd");
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Alt", Kategorieart.AUSGABE, true,
				true, true);
		UUID unbenutzt = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Garten");

		for (UUID ersatz : new UUID[] { UUID.randomUUID(), fremde, ausgeblendet }) {
			ersatzFehler(loeschen(haushalt, versicherung, 0, ersatz), "Unbekannt");
			ersatzFehler(loeschen(haushalt, unbenutzt, 0, ersatz), "Unbekannt");
		}

		assertThat(vorhanden(versicherung)).isTrue();
		assertThat(vorhanden(unbenutzt)).isTrue();
		assertThat(kategorieDesVertrags(vertrag)).isEqualTo(versicherung);
	}

	/** Nicht die Kategorie selbst, dieselbe Art und jede Verwendung, die gebraucht wird. */
	@Test
	void ersatzMussPassen() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		vertragAnlegen(versicherung).andExpect(status().isCreated());
		UUID gehalt = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.GEHALT);
		UUID lebensmittel = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.LEBENSMITTEL);
		UUID nurVertraege = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Nur Verträge", Kategorieart.AUSGABE,
				false, true, false);

		ersatzFehler(loeschen(haushalt, versicherung, 0, versicherung), "ErsatzPasstNicht");
		ersatzFehler(loeschen(haushalt, versicherung, 0, gehalt), "ErsatzPasstNicht");
		ersatzFehler(loeschen(haushalt, versicherung, 0, lebensmittel), "ErsatzPasstNicht");
		ersatzFehler(loeschen(haushalt, gehalt, 0, lebensmittel), "ErsatzPasstNicht");

		// Buchungen gibt es noch nicht (#417): Für die Verträge reicht die Verwendung für Verträge.
		loeschen(haushalt, versicherung, 0, nurVertraege).andExpect(status().isNoContent());
	}

	/** Scheitert das Umstellen eines Vertrags, bleibt alles, wie es war: die Kategorie und alle Verträge. */
	@Test
	void fehlerBeimUmstellenLaesstAllesUnveraendert() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		UUID sonstiges = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.SONSTIGES);
		UUID erster = id(vertragAnlegen(versicherung));
		UUID kaputt = id(vertragAnlegen(versicherung));
		// Verletzt ErsterPreisAbBeginn, eine Regel nur der Anwendung: Das Speichern beim Umstellen scheitert.
		jdbc.sql("UPDATE vertrag_preis SET gueltig_ab = gueltig_ab + 30 WHERE vertrag_id = ?").param(kaputt).update();

		loeschen(haushalt, versicherung, 0, sonstiges).andExpect(status().isBadRequest());

		assertThat(vorhanden(versicherung)).isTrue();
		assertThat(kategorieDesVertrags(erster)).isEqualTo(versicherung);
		assertThat(versionDesVertrags(erster)).isZero();
		assertThat(kategorieDesVertrags(kaputt)).isEqualTo(versicherung);
	}

	/** Alle Kategorien dürfen weg, auch die letzte; ein neuer Vertrag braucht dann erst eine neue. */
	@Test
	void auchDieLetzteKategorie() throws Exception {
		UUID wohnen = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.WOHNEN);
		jdbc.sql("DELETE FROM kategorie WHERE haushalt_id = ? AND id <> ?").params(haushalt.haushaltId(), wohnen)
				.update();

		loeschen(haushalt, wohnen, 0, null).andExpect(status().isNoContent());

		mockMvc.perform(get("/api/kategorien").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void veralteteVersionIstEinKonflikt() throws Exception {
		UUID garten = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Garten");
		jdbc.sql("UPDATE kategorie SET version = 1 WHERE id = ?").param(garten).update();

		loeschen(haushalt, garten, 0, null)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));

		assertThat(vorhanden(garten)).isTrue();
	}

	@Test
	void ohneVersionUngueltig() throws Exception {
		UUID garten = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Garten");

		mockMvc.perform(delete("/api/kategorien/{id}", garten).with(csrf()).with(haushalt.anmeldung()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	/** Trennung der Haushalte: Die Kategorie eines anderen Haushalts gibt es nicht, auch nicht zum Löschen. */
	@Test
	void kategorieEinesAnderenHaushaltsNichtGefunden() throws Exception {
		var anderer = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID fremde = TestKategorien.eigene(jdbc, anderer.haushaltId(), "Fremd");
		UUID eigene = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Eigen");

		loeschen(haushalt, fremde, 0, null)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		loeschen(haushalt, fremde, 0, eigene).andExpect(status().isNotFound());

		assertThat(vorhanden(fremde)).isTrue();
		assertThat(vorhanden(eigene)).isTrue();
	}

	/**
	 * Ordnet jemand die Kategorie gleichzeitig zu (gemeinsame Sperre wie {@code Kategorien.fuerVertragZuordnen}),
	 * wartet das Löschen und zählt danach die neue Zuordnung: ohne Ersatz 409, mit Ersatz wechselt auch sie.
	 */
	@Test
	void loeschenWartetAufGleichzeitigesZuordnen() throws Exception {
		UUID versicherung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		UUID sonstiges = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.SONSTIGES);
		UUID wohnen = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.WOHNEN);
		UUID vertrag = id(vertragAnlegen(wohnen));

		waehrendZuordnen(versicherung, vertrag, () -> loeschen(haushalt, versicherung, 0, null))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("WIRD_VERWENDET"));

		waehrendZuordnen(sonstiges, vertrag, () -> loeschen(haushalt, sonstiges, 0, versicherung))
				.andExpect(status().isNoContent());
		assertThat(kategorieDesVertrags(vertrag)).isEqualTo(versicherung);
	}

	/** Umgekehrt wartet das Zuordnen auf ein gleichzeitiges Löschen und findet die Kategorie danach nicht mehr. */
	@Test
	void zuordnenWartetAufGleichzeitigesLoeschen() throws Exception {
		UUID garten = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Garten");
		CountDownLatch geloescht = new CountDownLatch(1);
		CountDownLatch weiter = new CountDownLatch(1);
		ExecutorService threads = Executors.newFixedThreadPool(2);
		try {
			Future<?> loeschen = threads.submit(() -> transaktion.executeWithoutResult(status -> {
				jdbc.sql("SELECT id FROM kategorie WHERE id = ? FOR UPDATE").param(garten).query(UUID.class).single();
				jdbc.sql("DELETE FROM kategorie WHERE id = ?").param(garten).update();
				geloescht.countDown();
				warten(weiter);
			}));
			assertThat(geloescht.await(30, TimeUnit.SECONDS)).isTrue();
			Future<ResultActions> zuordnen = threads.submit(() -> vertragAnlegen(garten));
			aufSperreWarten();
			weiter.countDown();
			loeschen.get(30, TimeUnit.SECONDS);

			zuordnen.get(30, TimeUnit.SECONDS)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.felder[0].feld").value("kategorieId"))
					.andExpect(jsonPath("$.felder[0].code").value("Unbekannt"));
		}
		finally {
			threads.shutdownNow();
		}
	}

	/**
	 * Hält die Kategorie wie beim Zuordnen gesperrt und stellt den Vertrag auf sie um; {@code loeschen} läuft
	 * währenddessen an, muss warten und sieht nach dem Commit die Zuordnung.
	 */
	private ResultActions waehrendZuordnen(UUID kategorie, UUID vertrag, Callable<ResultActions> loeschen)
			throws Exception {
		CountDownLatch zugeordnet = new CountDownLatch(1);
		CountDownLatch weiter = new CountDownLatch(1);
		ExecutorService threads = Executors.newFixedThreadPool(2);
		try {
			Future<?> zuordnen = threads.submit(() -> transaktion.executeWithoutResult(status -> {
				jdbc.sql("SELECT id FROM kategorie WHERE id = ? FOR SHARE").param(kategorie).query(UUID.class)
						.single();
				jdbc.sql("UPDATE vertrag SET kategorie_id = ?, version = version + 1 WHERE id = ?")
						.params(kategorie, vertrag).update();
				zugeordnet.countDown();
				warten(weiter);
			}));
			assertThat(zugeordnet.await(30, TimeUnit.SECONDS)).isTrue();
			Future<ResultActions> ergebnis = threads.submit(loeschen);
			aufSperreWarten();
			weiter.countDown();
			zuordnen.get(30, TimeUnit.SECONDS);
			return ergebnis.get(30, TimeUnit.SECONDS);
		}
		finally {
			threads.shutdownNow();
		}
	}

	private ResultActions loeschen(TestHaushalt als, UUID id, long version, UUID ersatzId) throws Exception {
		MockHttpServletRequestBuilder anfrage = delete("/api/kategorien/{id}", id).with(csrf()).with(als.anmeldung())
				.param("version", String.valueOf(version));
		if (ersatzId != null) {
			anfrage.param("ersatzId", ersatzId.toString());
		}
		return mockMvc.perform(anfrage);
	}

	private static void ersatzFehler(ResultActions ergebnis, String code) throws Exception {
		ergebnis.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder.length()").value(1))
				.andExpect(jsonPath("$.felder[0].feld").value("ersatzId"))
				.andExpect(jsonPath("$.felder[0].code").value(code));
	}

	private boolean vorhanden(UUID kategorie) {
		return jdbc.sql("SELECT count(*) FROM kategorie WHERE id = ?").param(kategorie).query(Long.class).single() == 1;
	}

	private UUID kategorieDesVertrags(UUID vertrag) {
		return jdbc.sql("SELECT kategorie_id FROM vertrag WHERE id = ?").param(vertrag).query(UUID.class).single();
	}

	private long versionDesVertrags(UUID vertrag) {
		return jdbc.sql("SELECT version FROM vertrag WHERE id = ?").param(vertrag).query(Long.class).single();
	}

	/** Ein monatliches Abo seit einem Jahr. */
	private String vertrag(UUID kategorieId) {
		String beginn = LocalDate.now(clock).minusYears(1).toString();
		return """
				{"anbieter": "Tierversicherung", "bezeichnung": null, "kategorieId": "%s", "vertragsnummer": null,
				 "waehrung": "EUR", "preise": [{"gueltigAb": "%s", "betrag": "9.99"}], "zahlweise": "MONATLICH",
				 "zahlungsweg": "KREDITKARTE", "einmalkosten": [], "preissteigerung": null, "preisgarantieBis": null,
				 "erinnerungSonderkuendigung": false, "kuendbar": true, "beginn": "%s", "laufzeitende": null,
				 "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 0, "gekuendigtZum": null,
				 "notiz": null}""".formatted(kategorieId, beginn, beginn);
	}

	private ResultActions vertragAnlegen(UUID kategorieId) throws Exception {
		return mockMvc.perform(post("/api/vertraege").with(csrf()).with(haushalt.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(vertrag(kategorieId)));
	}

	private static UUID id(ResultActions ergebnis) throws Exception {
		String json = ergebnis.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return UUID.fromString(com.jayway.jsonpath.JsonPath.read(json, "$.id"));
	}

	private static void warten(CountDownLatch weiter) {
		try {
			weiter.await(30, TimeUnit.SECONDS);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/** Bis eine andere Verbindung auf eine Sperre wartet. */
	private void aufSperreWarten() throws InterruptedException {
		long bis = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (jdbc.sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()"
						+ " AND wait_event_type = 'Lock'")
				.query(Long.class).single() == 0) {
			if (System.nanoTime() > bis) {
				fail("The request does not wait for the other transaction.");
			}
			Thread.sleep(20);
		}
	}

}
