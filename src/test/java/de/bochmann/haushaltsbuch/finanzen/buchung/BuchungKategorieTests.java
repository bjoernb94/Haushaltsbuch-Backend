package de.bochmann.haushaltsbuch.finanzen.buchung;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.kategorien.Kategorieart;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Kategorie an der Buchung (AN-10, AN-11, HK-2, HK-4, HK-5): beim Erfassen und Ändern, in Antwort und Liste, in der
 * Nutzung des Katalogs und beim Löschen einer Kategorie mit Ersatz.
 */
@IntegrationTest
class BuchungKategorieTests {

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

	private String konto;

	private UUID lebensmittel;

	private UUID freizeit;

	@BeforeEach
	void kontoAnlegen() throws Exception {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		konto = konto(haushalt);
		lebensmittel = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.LEBENSMITTEL);
		freizeit = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.FREIZEIT);
	}

	// --- Hilfen ---

	private static String json(@Nullable Object wert) {
		return wert == null ? "null" : "\"" + wert + "\"";
	}

	private String konto(TestHaushalt als) throws Exception {
		String body = """
				{"bankSchluessel": "ING", "bankName": null, "name": "Haushaltskonto", "kontotyp": "GIROKONTO",
				 "waehrung": "EUR", "iban": "%s", "zinssatz": null}
				""".formatted(Testibans.deutsch(Testibans.ING, KONTONUMMERN.getAndIncrement()));
		return JsonPath.read(mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf()).with(als.anmeldung())
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private ResultActions erfassen(TestHaushalt als, String kontoId, String richtung, @Nullable UUID kategorieId)
			throws Exception {
		boolean erste = jdbc.sql("SELECT count(*) FROM buchung WHERE bankkonto_id = ?")
				.param(UUID.fromString(kontoId)).query(Long.class).single() == 0;
		String body = """
				{"richtung": "%s", "betrag": "42", "datum": "%s", "name": "Einkauf", "verwendungszweck": null,
				 "kontostandDavor": %s, "kategorieId": %s}
				""".formatted(richtung, HEUTE.minusDays(2), erste ? "\"1000\"" : "null", json(kategorieId));
		return mockMvc.perform(post("/api/finanzen/bankkonten/{id}/buchungen", kontoId).with(csrf())
				.with(als.anmeldung()).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** Eine Ausgabe von Hand im eigenen Konto; liefert die ID. */
	private String erfasst(@Nullable UUID kategorieId) throws Exception {
		return JsonPath.read(erfassen(haushalt, konto, "AUSGABE", kategorieId).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	/** Wie die Übernahme eines Imports sie anlegt: aus einem Kontoauszug, mit dem Namen laut Bank. */
	private String importiert(String kontoId) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name_laut_bank, verwendungszweck,
				    herkunft, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, -23.45, 'REWE MARKT GMBH', 'Kartenzahlung', 'IMPORT', 0, now(), now())""")
				.params(id, haushalt.haushaltId(), UUID.fromString(kontoId), HEUTE.minusDays(3))
				.update();
		return id.toString();
	}

	/**
	 * Ändert die Buchung mit ihren gespeicherten Angaben; nur {@code name} und {@code kategorieId} wie angegeben.
	 *
	 * @param name {@code null} behält bei einer von Hand den Namen, bei einer aus einem Auszug gilt der der Bank
	 */
	private ResultActions aendern(TestHaushalt als, String kontoId, String id, @Nullable String name,
			@Nullable UUID kategorieId) throws Exception {
		Map<String, Object> zeile = zeile(id);
		BigDecimal betrag = (BigDecimal) zeile.get("betrag");
		String eigenerName = name != null || "IMPORT".equals(zeile.get("herkunft")) ? name
				: (String) zeile.get("name");
		String body = """
				{"version": %d, "richtung": "%s", "betrag": "%s", "datum": "%s", "name": %s, "verwendungszweck": %s,
				 "kategorieId": %s}
				""".formatted((Long) zeile.get("version"), betrag.signum() < 0 ? "AUSGABE" : "EINNAHME",
				betrag.abs().toPlainString(), zeile.get("datum"), json(eigenerName), json(zeile.get("verwendungszweck")),
				json(kategorieId));
		return mockMvc.perform(put("/api/finanzen/bankkonten/{konto}/buchungen/{id}", kontoId, id).with(csrf())
				.with(als.anmeldung()).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions aendern(String id, @Nullable UUID kategorieId) throws Exception {
		return aendern(haushalt, konto, id, null, kategorieId);
	}

	private Map<String, Object> zeile(String id) {
		return jdbc.sql("SELECT * FROM buchung WHERE id = ?").param(UUID.fromString(id)).query().singleRow();
	}

	private long buchungsstand(String kontoId) {
		return jdbc.sql("SELECT buchungsstand FROM bankkonto WHERE id = ?").param(UUID.fromString(kontoId))
				.query(Long.class).single();
	}

	private void vonRegel(String id, UUID kategorieId) {
		jdbc.sql("UPDATE buchung SET kategorie_id = ?, kategorie_herkunft = 'REGEL' WHERE id = ?")
				.params(kategorieId, UUID.fromString(id)).update();
	}

	private void feldfehler(ResultActions antwort, String feld, String code) throws Exception {
		antwort.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value(feld))
				.andExpect(jsonPath("$.felder[0].code").value(code));
	}

	private ResultActions katalog(TestHaushalt als) throws Exception {
		return mockMvc.perform(get("/api/kategorien").with(als.anmeldung())).andExpect(status().isOk());
	}

	// --- Erfassen und Anzeigen ---

	/** AN-10: Antwort und Liste nennen Kategorie und Herkunft. */
	@Test
	void erfasstMitKategorieVonHand() throws Exception {
		erfassen(haushalt, konto, "AUSGABE", lebensmittel)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.kategorie.id").value(lebensmittel.toString()))
				.andExpect(jsonPath("$.kategorie.schluessel").value("LEBENSMITTEL"))
				.andExpect(jsonPath("$.kategorie.name").isEmpty())
				.andExpect(jsonPath("$.kategorie.farbe").value("GRUEN"))
				.andExpect(jsonPath("$.kategorieHerkunft").value("VON_HAND"));

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}/buchungen", konto).with(haushalt.anmeldung())
						.param("monat", HEUTE.minusDays(2).toString().substring(0, 7)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.monate[0].buchungen[?(@.herkunft == 'VON_HAND')].kategorie.id")
						.value(lebensmittel.toString()))
				.andExpect(jsonPath("$.monate[0].buchungen[?(@.herkunft == 'VON_HAND')].kategorieHerkunft")
						.value("VON_HAND"));
	}

	/** Ohne Kategorie ist die Buchung offen; Anfangsbestand und Ausgleich haben nie eine (AN-10). */
	@Test
	void ohneKategorieOffen() throws Exception {
		erfassen(haushalt, konto, "AUSGABE", null)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.kategorie").isEmpty())
				.andExpect(jsonPath("$.kategorieHerkunft").isEmpty());

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}/buchungen", konto).with(haushalt.anmeldung())
						.param("suche", "Einkauf").param("betrag", "42"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.monate[*].buchungen[*].kategorie").value(everyItem(nullValue())))
				.andExpect(jsonPath("$.monate[*].buchungen[*].kategorieHerkunft").value(everyItem(nullValue())));
	}

	/** Erlaubt ist jede Kategorie für Buchungen, unabhängig von der Richtung: eine Erstattung als Lebensmittel. */
	@Test
	void kategorieUnabhaengigVonDerRichtung() throws Exception {
		erfassen(haushalt, konto, "AUSGABE", null).andExpect(status().isCreated());
		UUID gehalt = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.GEHALT);
		UUID umbuchung = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.UMBUCHUNG);

		erfassen(haushalt, konto, "EINNAHME", lebensmittel).andExpect(status().isCreated());
		erfassen(haushalt, konto, "AUSGABE", gehalt).andExpect(status().isCreated());
		erfassen(haushalt, konto, "AUSGABE", umbuchung).andExpect(status().isCreated());
	}

	/** Unbekannt, aus einem anderen Haushalt, nur für Verträge oder ausgeblendet: Feldfehler, nichts gespeichert. */
	@Test
	void unpassendeKategorieUnbekannt() throws Exception {
		erfassen(haushalt, konto, "AUSGABE", null).andExpect(status().isCreated());
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		UUID fremde = TestKategorien.id(jdbc, fremder.haushaltId(), KategorieSchluessel.LEBENSMITTEL);
		UUID nurVertraege = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Kredit", Kategorieart.AUSGABE, false,
				true, false);
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Alt", Kategorieart.AUSGABE, true,
				false, true);

		for (UUID kategorie : new UUID[] {UUID.randomUUID(), fremde, nurVertraege, ausgeblendet}) {
			feldfehler(erfassen(haushalt, konto, "AUSGABE", kategorie), "kategorieId", "Unbekannt");
		}
		assertThat(jdbc.sql("SELECT count(*) FROM buchung WHERE bankkonto_id = ?").param(UUID.fromString(konto))
				.query(Long.class).single()).isOne();
	}

	// --- Ändern ---

	/**
	 * Nur eine andere Kategorie als die gespeicherte zählt als von Hand gesetzt: Wer nur den Namen ändert, lässt die
	 * Zuordnung einer Regel stehen; {@code null} macht die Buchung offen.
	 */
	@Test
	void nurEineAndereKategorieIstVonHand() throws Exception {
		String id = erfasst(null);
		vonRegel(id, lebensmittel);

		aendern(haushalt, konto, id, "Wocheneinkauf", lebensmittel)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kategorie.id").value(lebensmittel.toString()))
				.andExpect(jsonPath("$.kategorieHerkunft").value("REGEL"));
		aendern(id, freizeit)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kategorie.id").value(freizeit.toString()))
				.andExpect(jsonPath("$.kategorieHerkunft").value("VON_HAND"));
		aendern(id, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kategorie").isEmpty())
				.andExpect(jsonPath("$.kategorieHerkunft").isEmpty());
		assertThat(zeile(id)).containsEntry("kategorie_id", null).containsEntry("kategorie_herkunft", null);
	}

	/**
	 * AN-11: Auch eine Buchung aus einem Auszug bekommt eine Kategorie. Ändert sich nur die Kategorie, steigt die
	 * {@code version} der Buchung, der Buchungsstand des Kontos bleibt; mit dem Namen steigt auch er.
	 */
	@Test
	void nurKategorieLaesstDenBuchungsstand() throws Exception {
		erfassen(haushalt, konto, "AUSGABE", null).andExpect(status().isCreated());
		String id = importiert(konto);
		long stand = buchungsstand(konto);

		aendern(id, lebensmittel)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.name").value("REWE MARKT GMBH"))
				.andExpect(jsonPath("$.kategorieHerkunft").value("VON_HAND"));
		assertThat(buchungsstand(konto)).isEqualTo(stand);
		aendern(haushalt, konto, id, "Rewe", lebensmittel)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2));
		assertThat(buchungsstand(konto)).isEqualTo(stand + 1);
	}

	/** AN-19: Eine ausgeblendete Kategorie bleibt an der Buchung, die sie schon hat; neu setzen lässt sie sich nicht. */
	@Test
	void ausgeblendeteBleibtAnDerBuchung() throws Exception {
		String id = erfasst(lebensmittel);
		String andere = erfasst(null);
		jdbc.sql("UPDATE kategorie SET ausgeblendet = TRUE WHERE id = ?").param(lebensmittel).update();

		aendern(haushalt, konto, id, "Wocheneinkauf", lebensmittel)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kategorie.id").value(lebensmittel.toString()));
		feldfehler(aendern(andere, lebensmittel), "kategorieId", "Unbekannt");
	}

	// --- Zugriff ---

	/** Pflicht-Test zur Trennung der Haushalte: Buchungen eines anderen Haushalts sind „nicht gefunden“. */
	@Test
	void buchungEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String id = erfasst(null);
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		UUID seine = TestKategorien.id(jdbc, fremder.haushaltId(), KategorieSchluessel.LEBENSMITTEL);

		aendern(fremder, konto, id, "Fremd", seine)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		aendern(fremder, konto(fremder), id, "Fremd", seine).andExpect(status().isNotFound());
		assertThat(zeile(id)).containsEntry("kategorie_id", null);
	}

	/** HK-2: Die Kategorie ändert nur, wer das Konto bearbeiten darf. */
	@Test
	void kontoEinesAnderenMitgliedsNurFuerInhaber() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		String seinKonto = konto(anderes);
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(seinKonto))
				.update();
		String id = importiert(seinKonto);

		aendern(haushalt, seinKonto, id, null, lebensmittel)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		aendern(anderes, seinKonto, id, null, lebensmittel).andExpect(status().isOk());
	}

	// --- Katalog ---

	/** HK-4: Die Nutzung zählt Buchungen in Konten, die der Nutzer sieht; andere nur als {@code weitereNichtSichtbare}. */
	@Test
	void nutzungZaehltSichtbareBuchungen() throws Exception {
		erfasst(lebensmittel);
		erfasst(lebensmittel);
		var anderes = haushalt.weiteresMitglied(jdbc);
		String privates = konto(anderes);
		vonRegel(importiert(privates), lebensmittel);
		vonRegel(importiert(privates), freizeit);

		String ansicht = "$[?(@.id == '%s')].nutzung";
		katalog(haushalt)
				.andExpect(jsonPath(ansicht.formatted(lebensmittel) + ".buchungen").value(2))
				.andExpect(jsonPath(ansicht.formatted(lebensmittel) + ".weitereNichtSichtbare").value(true))
				.andExpect(jsonPath(ansicht.formatted(freizeit) + ".buchungen").value(0))
				.andExpect(jsonPath(ansicht.formatted(freizeit) + ".weitereNichtSichtbare").value(true));
		katalog(anderes)
				.andExpect(jsonPath(ansicht.formatted(lebensmittel) + ".buchungen").value(1))
				.andExpect(jsonPath(ansicht.formatted(lebensmittel) + ".weitereNichtSichtbare").value(true))
				.andExpect(jsonPath(ansicht.formatted(freizeit) + ".weitereNichtSichtbare").value(false));
	}

	/**
	 * KT-9, HK-5: Löschen mit Ersatz stellt alle Buchungen um, auch in Konten, die der Nutzer nicht sieht; die Herkunft
	 * bleibt, die {@code version} steigt, der Buchungsstand nicht.
	 */
	@Test
	void ersatzStelltAuchNichtSichtbareBuchungenUm() throws Exception {
		String eigene = erfasst(lebensmittel);
		String privates = konto(haushalt.weiteresMitglied(jdbc));
		String nichtSichtbar = importiert(privates);
		vonRegel(nichtSichtbar, lebensmittel);
		long stand = buchungsstand(konto);

		mockMvc.perform(delete("/api/kategorien/{id}", lebensmittel).param("version", "0")
						.param("ersatzId", freizeit.toString()).with(csrf()).with(haushalt.anmeldung()))
				.andExpect(status().isNoContent());

		assertThat(zeile(eigene)).containsEntry("kategorie_id", freizeit)
				.containsEntry("kategorie_herkunft", "VON_HAND").containsEntry("version", 1L);
		assertThat(zeile(nichtSichtbar)).containsEntry("kategorie_id", freizeit)
				.containsEntry("kategorie_herkunft", "REGEL").containsEntry("version", 1L);
		assertThat(buchungsstand(konto)).isEqualTo(stand);
	}

	/** Benutzt eine Buchung die Kategorie, braucht das Löschen einen Ersatz (KT-9), auch wenn sie nicht sichtbar ist. */
	@Test
	void buchungBrauchtErsatz() throws Exception {
		vonRegel(importiert(konto(haushalt.weiteresMitglied(jdbc))), lebensmittel);

		mockMvc.perform(delete("/api/kategorien/{id}", lebensmittel).param("version", "0").with(csrf())
						.with(haushalt.anmeldung()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("WIRD_VERWENDET"));
	}

}
