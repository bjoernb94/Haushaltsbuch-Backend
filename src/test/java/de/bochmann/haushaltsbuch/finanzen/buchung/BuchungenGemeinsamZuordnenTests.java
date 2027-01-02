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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Mehrere Buchungen gemeinsam zuordnen und das rückgängig machen (AN-16, ADR 0059). */
@IntegrationTest
class BuchungenGemeinsamZuordnenTests {

	private static final AtomicLong KONTONUMMERN = new AtomicLong(5_000);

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

	/** Eine Buchung aus einem Auszug, direkt in die Tabelle; {@code herkunft} nur mit Kategorie. */
	private String buchung(String kontoId, @Nullable UUID kategorieId, @Nullable String herkunft) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name_laut_bank, herkunft,
				    kategorie_id, kategorie_herkunft, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, -12.50, 'REWE MARKT GMBH', 'IMPORT', ?, ?, 0, now(), now())""")
				.params(id, haushalt.haushaltId(), UUID.fromString(kontoId), HEUTE.minusDays(3), kategorieId, herkunft)
				.update();
		return id.toString();
	}

	private String buchung(@Nullable UUID kategorieId, @Nullable String herkunft) {
		return buchung(konto, kategorieId, herkunft);
	}

	private ResultActions zuordnen(TestHaushalt als, String kontoId, @Nullable UUID kategorieId, String... ids)
			throws Exception {
		String body = """
				{"buchungIds": [%s], "kategorieId": %s}
				""".formatted(Arrays.stream(ids).map(id -> "\"" + id + "\"").collect(Collectors.joining(", ")),
				kategorieId == null ? "null" : "\"" + kategorieId + "\"");
		return mockMvc.perform(put("/api/finanzen/bankkonten/{id}/buchungen/kategorien", kontoId).with(csrf())
				.with(als.anmeldung()).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** Ordnet im eigenen Konto zu; liefert die {@code zuordnungId}. */
	private String zugeordnet(@Nullable UUID kategorieId, String... ids) throws Exception {
		return JsonPath.read(zuordnen(haushalt, konto, kategorieId, ids).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.zuordnungId");
	}

	private ResultActions zuruecknehmen(TestHaushalt als, String kontoId, String zuordnungId) throws Exception {
		return mockMvc.perform(post("/api/finanzen/bankkonten/{id}/buchungen/kategorien/{zuordnung}/zuruecknehmen",
				kontoId, zuordnungId).with(csrf()).with(als.anmeldung()));
	}

	private void zurueckgenommen(String zuordnungId) throws Exception {
		zuruecknehmen(haushalt, konto, zuordnungId).andExpect(status().isNoContent());
	}

	/** Kategorie und Herkunft je Buchung. */
	private Map<String, List<Object>> stand(String... ids) {
		Map<String, List<Object>> stand = new HashMap<>();
		for (String id : ids) {
			Map<String, Object> zeile = jdbc.sql("SELECT kategorie_id, kategorie_herkunft FROM buchung WHERE id = ?")
					.param(UUID.fromString(id)).query().singleRow();
			List<Object> werte = new ArrayList<>();
			werte.add(zeile.get("kategorie_id"));
			werte.add(zeile.get("kategorie_herkunft"));
			stand.put(id, werte);
		}
		return stand;
	}

	private List<Object> stand(String id) {
		return stand(new String[] {id}).get(id);
	}

	private long version(String id) {
		return jdbc.sql("SELECT version FROM buchung WHERE id = ?").param(UUID.fromString(id)).query(Long.class)
				.single();
	}

	private long buchungsstand() {
		return jdbc.sql("SELECT buchungsstand FROM bankkonto WHERE id = ?").param(UUID.fromString(konto))
				.query(Long.class).single();
	}

	private long anzahlOhneKategorie() throws Exception {
		return ((Number) JsonPath.read(mockMvc.perform(get("/api/finanzen/bankkonten/{id}/buchungen", konto)
						.with(haushalt.anmeldung())).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.anzahlOhneKategorie")).longValue();
	}

	private void feldfehler(ResultActions antwort, String feld, String code) throws Exception {
		antwort.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value(feld))
				.andExpect(jsonPath("$.felder[0].code").value(code));
	}

	// --- Zuordnen ---

	/**
	 * Mit Kategorie immer von Hand, auch bei einer, die eine Regel derselben zugeordnet hat; der Buchungsstand bleibt,
	 * die Version der geänderten Buchungen steigt. Doppelte IDs zählen einmal.
	 */
	@Test
	void ordnetVonHandZu() throws Exception {
		String offen = buchung(null, null);
		String vonRegel = buchung(lebensmittel, "REGEL");
		String andere = buchung(freizeit, "VON_HAND");
		long stand = buchungsstand();

		zuordnen(haushalt, konto, lebensmittel, offen, vonRegel, andere, offen)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.zuordnungId").isNotEmpty())
				.andExpect(jsonPath("$.anzahl").value(3));
		for (String id : List.of(offen, vonRegel, andere)) {
			assertThat(stand(id)).containsExactly(lebensmittel, "VON_HAND");
			assertThat(version(id)).isEqualTo(1);
		}
		assertThat(buchungsstand()).isEqualTo(stand);
	}

	/** {@code null} macht die Buchungen offen, ohne Herkunft. */
	@Test
	void ohneKategorieOffen() throws Exception {
		String vonRegel = buchung(lebensmittel, "REGEL");
		String vonHand = buchung(freizeit, "VON_HAND");

		zugeordnet(null, vonRegel, vonHand);
		assertThat(stand(vonRegel)).containsExactly(null, null);
		assertThat(stand(vonHand)).containsExactly(null, null);
	}

	/** Alles oder nichts: Eine unbekannte Buchung oder eine eines anderen Kontos ergibt 404, keine ändert sich. */
	@Test
	void unbekannteBuchungNichtGefunden() throws Exception {
		String offen = buchung(null, null);
		String imAnderenKonto = buchung(konto(haushalt), null, null);

		for (String fremd : List.of(UUID.randomUUID().toString(), imAnderenKonto)) {
			zuordnen(haushalt, konto, lebensmittel, offen, fremd)
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		}
		assertThat(stand(offen)).containsExactly(null, null);
		assertThat(stand(imAnderenKonto)).containsExactly(null, null);
	}

	/** Die Kategorie muss für Buchungen sein und darf nicht ausgeblendet sein; 1 bis 500 Buchungen. */
	@Test
	void ungueltigeAngaben() throws Exception {
		String offen = buchung(null, null);
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Alt", Kategorieart.AUSGABE, true, false,
				true);
		UUID nurVertraege = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Vertrag", Kategorieart.AUSGABE, false,
				true, false);
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		UUID fremde = TestKategorien.id(jdbc, fremder.haushaltId(), KategorieSchluessel.LEBENSMITTEL);

		for (UUID kategorie : List.of(ausgeblendet, nurVertraege, fremde, UUID.randomUUID())) {
			feldfehler(zuordnen(haushalt, konto, kategorie, offen), "kategorieId", "Unbekannt");
		}
		feldfehler(zuordnen(haushalt, konto, lebensmittel), "buchungIds", "Size");
		String[] zuViele = new String[501];
		Arrays.fill(zuViele, offen);
		feldfehler(zuordnen(haushalt, konto, lebensmittel, zuViele), "buchungIds", "Size");
		assertThat(stand(offen)).containsExactly(null, null);
	}

	// --- Rückgängig ---

	/**
	 * Stellt je Buchung den alten Stand her, auch offen und durch eine Regel; danach ist die Zuordnung verbraucht, auch
	 * die Anzahl der offenen stimmt wieder.
	 */
	@Test
	void rueckgaengigStelltDenAltenStandHer() throws Exception {
		String offen = buchung(null, null);
		String vonRegel = buchung(lebensmittel, "REGEL");
		String vonHand = buchung(freizeit, "VON_HAND");
		Map<String, List<Object>> vorher = stand(offen, vonRegel, vonHand);
		long offeneVorher = anzahlOhneKategorie();

		String zuordnung = zugeordnet(lebensmittel, offen, vonRegel, vonHand);
		assertThat(anzahlOhneKategorie()).isEqualTo(offeneVorher - 1);
		zurueckgenommen(zuordnung);
		assertThat(stand(offen, vonRegel, vonHand)).isEqualTo(vorher);
		assertThat(anzahlOhneKategorie()).isEqualTo(offeneVorher);

		zuruecknehmen(haushalt, konto, zuordnung)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	/**
	 * Eine Buchung, die inzwischen eine andere Kategorie hat, bleibt; ebenso eine, deren alte Kategorie gelöscht ist.
	 * Eine inzwischen ausgeblendete kommt zurück.
	 */
	@Test
	void rueckgaengigLaesstGeaenderteStehen() throws Exception {
		UUID wirdAusgeblendet = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Kiosk");
		UUID wirdGeloescht = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Markt");
		String geaendert = buchung(null, null);
		String ausgeblendet = buchung(wirdAusgeblendet, "REGEL");
		String geloescht = buchung(wirdGeloescht, "VON_HAND");
		String zuordnung = zugeordnet(lebensmittel, geaendert, ausgeblendet, geloescht);

		jdbc.sql("UPDATE buchung SET kategorie_id = ? WHERE id = ?").params(freizeit, UUID.fromString(geaendert))
				.update();
		jdbc.sql("UPDATE kategorie SET ausgeblendet = TRUE WHERE id = ?").param(wirdAusgeblendet).update();
		jdbc.sql("DELETE FROM kategorie WHERE id = ?").param(wirdGeloescht).update();
		zurueckgenommen(zuordnung);

		assertThat(stand(geaendert)).containsExactly(freizeit, "VON_HAND");
		assertThat(stand(ausgeblendet)).containsExactly(wirdAusgeblendet, "REGEL");
		assertThat(stand(geloescht)).containsExactly(lebensmittel, "VON_HAND");
	}

	/** Nach dem Offenmachen kommt nur zurück, was noch offen ist. */
	@Test
	void rueckgaengigNachOffenmachen() throws Exception {
		String bleibtOffen = buchung(lebensmittel, "REGEL");
		String inzwischenZugeordnet = buchung(freizeit, "VON_HAND");
		String zuordnung = zugeordnet(null, bleibtOffen, inzwischenZugeordnet);
		jdbc.sql("UPDATE buchung SET kategorie_id = ?, kategorie_herkunft = 'VON_HAND' WHERE id = ?")
				.params(lebensmittel, UUID.fromString(inzwischenZugeordnet)).update();

		zurueckgenommen(zuordnung);
		assertThat(stand(bleibtOffen)).containsExactly(lebensmittel, "REGEL");
		assertThat(stand(inzwischenZugeordnet)).containsExactly(lebensmittel, "VON_HAND");
	}

	/** Nur die letzte Zuordnung je Konto lässt sich zurücknehmen; eine gelöschte Buchung fällt heraus. */
	@Test
	void nurDieLetzteJeKonto() throws Exception {
		String erste = buchung(null, null);
		String zweite = buchung(null, null);
		String geloescht = buchung(null, null);
		String alt = zugeordnet(lebensmittel, erste);
		String neu = zugeordnet(freizeit, zweite, geloescht);
		// Ein anderes Konto hat seine eigene.
		String anderesKonto = konto(haushalt);
		String dort = buchung(anderesKonto, null, null);
		zuordnen(haushalt, anderesKonto, lebensmittel, dort).andExpect(status().isOk());

		zuruecknehmen(haushalt, konto, alt).andExpect(status().isNotFound());
		jdbc.sql("DELETE FROM buchung WHERE id = ?").param(UUID.fromString(geloescht)).update();
		zuruecknehmen(haushalt, anderesKonto, neu).andExpect(status().isNotFound());
		zurueckgenommen(neu);
		assertThat(stand(erste)).containsExactly(lebensmittel, "VON_HAND");
		assertThat(stand(zweite)).containsExactly(null, null);
		assertThat(stand(dort)).containsExactly(lebensmittel, "VON_HAND");
		assertThat(jdbc.sql("SELECT count(*) FROM buchung_sammelzuordnung WHERE bankkonto_id = ?")
				.param(UUID.fromString(konto)).query(Long.class).single()).isZero();
	}

	// --- Zugriff ---

	/** Pflicht-Test zur Trennung der Haushalte: Konto, Buchungen und Zuordnung eines anderen Haushalts gibt es nicht. */
	@Test
	void andererHaushaltNichtGefunden() throws Exception {
		String offen = buchung(null, null);
		String zuordnung = zugeordnet(lebensmittel, offen);
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		String seinKonto = konto(fremder);
		UUID seine = TestKategorien.id(jdbc, fremder.haushaltId(), KategorieSchluessel.FREIZEIT);

		zuordnen(fremder, konto, seine, offen)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		zuordnen(fremder, seinKonto, seine, offen).andExpect(status().isNotFound());
		zuruecknehmen(fremder, konto, zuordnung).andExpect(status().isNotFound());
		zuruecknehmen(fremder, seinKonto, zuordnung).andExpect(status().isNotFound());
		assertThat(stand(offen)).containsExactly(lebensmittel, "VON_HAND");
	}

	/** HK-2: Zuordnen und zurücknehmen darf nur, wer das Konto bearbeiten darf. */
	@Test
	void kontoEinesAnderenMitgliedsNurFuerInhaber() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		String seinKonto = konto(anderes);
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(seinKonto))
				.update();
		String id = buchung(seinKonto, null, null);

		zuordnen(haushalt, seinKonto, lebensmittel, id)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		String zuordnung = JsonPath.read(zuordnen(anderes, seinKonto, lebensmittel, id).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.zuordnungId");
		zuruecknehmen(haushalt, seinKonto, zuordnung)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		assertThat(stand(id)).containsExactly(lebensmittel, "VON_HAND");
	}

}
