package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class BankkontoControllerTests {

	private static final String ING_IBAN = Testibans.deutsch(Testibans.ING, 1234567890L);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private Identitaetsanbieter identitaetsanbieter;

	private TestHaushalt haushalt;

	@BeforeEach
	void haushalt() {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
	}

	/** Ein Konto als JSON; {@code null} wird {@code null}, alles andere ein String. */
	private static String konto(String bankSchluessel, String bankName, String name, String kontotyp, String iban,
			String zinssatz) {
		return """
				{"bankSchluessel": %s, "bankName": %s, "name": %s, "kontotyp": %s, "waehrung": "EUR", "iban": %s,
				 "zinssatz": %s}
				""".formatted(json(bankSchluessel), json(bankName), json(name), json(kontotyp), json(iban),
				json(zinssatz));
	}

	private static String girokonto(String iban) {
		return konto("ING", null, "Haushaltskonto", "GIROKONTO", iban, null);
	}

	private static String json(String wert) {
		return wert == null ? "null" : "\"" + wert + "\"";
	}

	private ResultActions anlegen(TestHaushalt als, String body) throws Exception {
		return mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf()).with(als.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private String angelegt(TestHaushalt als, String body) throws Exception {
		return anlegen(als, body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	@Test
	void legtEigenesPrivatesKontoAnMitBereinigterIban() throws Exception {
		var antwort = anlegen(haushalt, konto("ING", null, "Rücklagen", "TAGESGELD", Testibans.eingetippt(ING_IBAN),
				"2.5"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bank.schluessel").value("ING"))
				.andExpect(jsonPath("$.bank.name").value("ING"))
				.andExpect(jsonPath("$.bank.lesbareFormate", contains("CSV", "PDF")))
				.andExpect(jsonPath("$.name").value("Rücklagen"))
				.andExpect(jsonPath("$.kontotyp").value("TAGESGELD"))
				.andExpect(jsonPath("$.waehrung").value("EUR"))
				.andExpect(jsonPath("$.iban").value(ING_IBAN))
				.andExpect(jsonPath("$.zinssatz").value("2.50"))
				.andExpect(jsonPath("$.inhaberId").value(haushalt.nutzerId().toString()))
				.andExpect(jsonPath("$.inhaberVorname").isEmpty())
				.andExpect(jsonPath("$.sichtbarFuerHaushalt").value(false))
				.andExpect(jsonPath("$.bearbeitbar").value(true))
				.andExpect(jsonPath("$.kontostand").isEmpty())
				.andExpect(jsonPath("$.stand").isEmpty())
				.andExpect(jsonPath("$.buchungenVonHand").value(0))
				.andExpect(jsonPath("$.version").value(0))
				.andReturn().getResponse();

		String id = JsonPath.read(antwort.getContentAsString(), "$.id");
		assertThat(antwort.getHeader("Location")).endsWith("/api/finanzen/bankkonten/" + id);
		assertThat(jdbc.sql("SELECT haushalt_id FROM bankkonto WHERE id = ?").param(UUID.fromString(id))
				.query(UUID.class).single()).isEqualTo(haushalt.haushaltId());
	}

	/** Das einzelne Konto hat alle Felder wie beim Anlegen und die Angaben für „Konto bearbeiten“. */
	@Test
	void ruftEigenesKontoAb() throws Exception {
		String angelegt = angelegt(haushalt, girokonto(ING_IBAN));
		String id = JsonPath.read(angelegt, "$.id");

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(content().json(angelegt.replaceFirst("}$",
						", \"waehrungAenderbar\": true, \"ibanAenderbar\": true, \"anzahlBuchungen\": 0,"
								+ " \"buchungsstand\": 0, \"ersterBuchungstag\": null, \"abgedeckteZeitraeume\": [],"
								+ " \"eingegebenerKontostand\": null, \"kontostandLautAuszug\": null,"
								+ " \"abweichungVomAuszug\": null, \"aktuellerMonat\": null}"),
						JsonCompareMode.STRICT));
	}

	@Test
	void andereBankMitNamenUndAuslaendischerIban() throws Exception {
		anlegen(haushalt, konto(null, "Sparkasse Köln", "Notgroschen", "SPARKONTO", "AT611904300234573201", null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bank.schluessel").isEmpty())
				.andExpect(jsonPath("$.bank.name").value("Sparkasse Köln"))
				.andExpect(jsonPath("$.bank.lesbareFormate", hasSize(0)))
				.andExpect(jsonPath("$.zinssatz").isEmpty());
	}

	/** Bei einer IBAN aus einem anderen Land kennt der Katalog die Bank nicht und prüft nur die Prüfsumme. */
	@Test
	void auslaendischeIbanBeiBekannterBank() throws Exception {
		anlegen(haushalt, konto("ING", null, "Konto in den Niederlanden", "GIROKONTO", "NL20INGB0001234567", null))
				.andExpect(status().isCreated());
	}

	/** FÜ-1: je Bank eine Gruppe, Banken alphabetisch, darin die Konten nach Name. */
	@Test
	void listetKontenNachBankGruppiert() throws Exception {
		angelegt(haushalt, konto("ING", null, "Rücklagen", "TAGESGELD", ING_IBAN, null));
		angelegt(haushalt, konto("ING", null, "Haushaltskonto", "GIROKONTO",
				Testibans.deutsch(Testibans.ING, 2L), null));
		angelegt(haushalt, konto("DEUTSCHE_BANK", null, "Gehalt", "GIROKONTO",
				Testibans.deutsch(Testibans.DEUTSCHE_BANK, 3L), null));
		angelegt(haushalt, konto(null, "Commerzbank", "Festgeld", "FESTGELD",
				Testibans.deutsch(Testibans.COMMERZBANK, 4L), "3"));

		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[0].bank.name").value("Commerzbank"))
				.andExpect(jsonPath("$[0].bankkonten[0].name").value("Festgeld"))
				.andExpect(jsonPath("$[1].bank.name").value("Deutsche Bank"))
				.andExpect(jsonPath("$[2].bank.schluessel").value("ING"))
				.andExpect(jsonPath("$[2].bankkonten[0].name").value("Haushaltskonto"))
				.andExpect(jsonPath("$[2].bankkonten[1].name").value("Rücklagen"));
	}

	@Test
	void listetBekannteBankenUndDieAnderenDesHaushalts() throws Exception {
		angelegt(haushalt, konto(null, "Volksbank", "Alt", "GIROKONTO", "NL91ABNA0417164300", null));
		angelegt(haushalt, konto(null, "Commerzbank", "Festgeld", "FESTGELD",
				Testibans.deutsch(Testibans.COMMERZBANK, 4L), null));

		mockMvc.perform(get("/api/finanzen/banken").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						[{"schluessel": "ING", "name": "ING", "lesbareFormate": ["CSV", "PDF"]},
						 {"schluessel": "DEUTSCHE_BANK", "name": "Deutsche Bank", "lesbareFormate": []},
						 {"schluessel": "FNZ", "name": "FNZ Bank", "lesbareFormate": []},
						 {"schluessel": null, "name": "Commerzbank", "lesbareFormate": []},
						 {"schluessel": null, "name": "Volksbank", "lesbareFormate": []}]
						""", JsonCompareMode.STRICT));
	}

	/** Eine andere Bank in anderer Schreibweise bleibt eine Gruppe: Es gilt die schon verwendete. */
	@Test
	void andereBankBekommtVorhandeneSchreibweise() throws Exception {
		angelegt(haushalt, konto(null, "Sparkasse Köln", "Erstes", "GIROKONTO", "NL91ABNA0417164300", null));

		anlegen(haushalt, konto(null, "SPARKASSE köln", "Zweites", "GIROKONTO", "AT611904300234573201", null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.bank.name").value("Sparkasse Köln"));
		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].bankkonten", hasSize(2)));
	}

	/** Pflicht-Test zur Trennung der Haushalte: Ein fremdes Konto ist für andere „nicht gefunden“. */
	@Test
	void kontoEinesAnderenHaushaltsNichtGefunden() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(fremder.anmeldung()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		mockMvc.perform(get("/api/finanzen/bankkonten").with(fremder.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(0)));
	}

	/** Die Eindeutigkeit gilt je Haushalt: Ein anderer Haushalt darf dieselbe IBAN haben. */
	@Test
	void ibanEinesAnderenHaushaltsIstFrei() throws Exception {
		angelegt(haushalt, girokonto(ING_IBAN));
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		anlegen(fremder, girokonto(ING_IBAN)).andExpect(status().isCreated());
	}

	/** KA-9: Ein privates Konto eines anderen Mitglieds fehlt in Liste und Bankauswahl und ergibt 404. */
	@Test
	void privatesKontoEinesAnderenMitgliedsNichtSichtbar() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		String id = JsonPath.read(angelegt(anderes, konto(null, "Commerzbank", "Privat", "GIROKONTO",
				Testibans.deutsch(Testibans.COMMERZBANK, 4L), null)), "$.id");

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$", hasSize(0)));
		mockMvc.perform(get("/api/finanzen/banken").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$", hasSize(3)));
		// Der Inhaber selbst sieht es.
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(anderes.anmeldung()))
				.andExpect(status().isOk());
	}

	@Test
	void abrufenOhneGebuchteKomponenteVerboten() throws Exception {
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/finanzen/bankkonten").with(ohne.anmeldung()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
		mockMvc.perform(get("/api/finanzen/banken").with(ohne.anmeldung()))
				.andExpect(status().isForbidden());
	}

	@Test
	void unbekanntesKontoNichtGefunden() throws Exception {
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", UUID.randomUUID()).with(haushalt.anmeldung()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
	}

	private void feldfehler(String body, String feld, String code) throws Exception {
		anlegen(haushalt, body)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value(feld))
				.andExpect(jsonPath("$.felder[0].code").value(code));
	}

	@Test
	void pflichtfelder() throws Exception {
		feldfehler(konto("ING", null, " ", "GIROKONTO", ING_IBAN, null), "name", "NotNull");
		feldfehler(konto("ING", null, "Konto", null, ING_IBAN, null), "kontotyp", "NotNull");
		feldfehler(konto("ING", null, "Konto", "GIROKONTO", "", null), "iban", "NotNull");
		feldfehler(konto("ING", null, "Konto", "GIROKONTO", ING_IBAN, null).replace("\"EUR\"", "\"XYZ\""), "waehrung",
				"ErlaubteWaehrung");
	}

	@Test
	void ibanUngueltig() throws Exception {
		feldfehler(girokonto(ING_IBAN.substring(0, 21)), "iban", "Iban");
		feldfehler(girokonto("DE00" + ING_IBAN.substring(4)), "iban", "Iban");
	}

	@Test
	void genauEineBank() throws Exception {
		feldfehler(konto(null, null, "Konto", "GIROKONTO", ING_IBAN, null), "bankSchluessel", "GenauEineBank");
		feldfehler(konto("ING", "Sparkasse", "Konto", "GIROKONTO", ING_IBAN, null), "bankSchluessel",
				"GenauEineBank");
	}

	@Test
	void bankSchluesselUnbekannt() throws Exception {
		feldfehler(konto("SPARKASSE", null, "Konto", "GIROKONTO", "NL91ABNA0417164300", null), "bankSchluessel",
				"Unbekannt");
	}

	@Test
	void andereBankStehtInDerAuswahl() throws Exception {
		anlegen(haushalt, konto(null, "ing", "Konto", "GIROKONTO", "NL91ABNA0417164300", null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("bankName"))
				.andExpect(jsonPath("$.felder[0].code").value("BankInAuswahl"))
				.andExpect(jsonPath("$.felder[0].parameter.bank").value("ING"));
	}

	@Test
	void zinssatzBeimGirokonto() throws Exception {
		feldfehler(konto("ING", null, "Konto", "GIROKONTO", ING_IBAN, "0.5"), "zinssatz", "KeinZinssatzBeimGirokonto");
	}

	@Test
	void zinssatzUngueltig() throws Exception {
		feldfehler(konto("ING", null, "Konto", "TAGESGELD", ING_IBAN, "2,25"), "zinssatz", "Dezimalzahl");
		feldfehler(konto("ING", null, "Konto", "TAGESGELD", ING_IBAN, "2.255"), "zinssatz", "Digits");
		feldfehler(konto("ING", null, "Konto", "TAGESGELD", ING_IBAN, "-1"), "zinssatz", "DecimalMin");
		feldfehler(konto("ING", null, "Konto", "TAGESGELD", ING_IBAN, "100.01"), "zinssatz", "DecimalMax");
	}

	@Test
	void zinssatzNullIstErlaubt() throws Exception {
		anlegen(haushalt, konto("ING", null, "Konto", "FESTGELD", ING_IBAN, "0"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.zinssatz").value("0.00"));
	}

	/** KA-10, auch in anderer Schreibweise. */
	@Test
	void ibanImHaushaltSchonVergeben() throws Exception {
		angelegt(haushalt, girokonto(ING_IBAN));

		feldfehler(konto("ING", null, "Zweites", "TAGESGELD", Testibans.eingetippt(ING_IBAN), null), "iban",
				"IbanVergeben");
	}

	/** KA-10: auch gegen private Konten anderer Mitglieder, die der Nutzer nicht sieht. */
	@Test
	void ibanEinesPrivatenKontosEinesAnderenMitgliedsVergeben() throws Exception {
		angelegt(haushalt.weiteresMitglied(jdbc), girokonto(ING_IBAN));

		feldfehler(girokonto(ING_IBAN), "iban", "IbanVergeben");
	}

	/** KA-12: Die IBAN gehört laut Bankleitzahl zu einer anderen bekannten Bank. */
	@Test
	void ibanGehoertZuAndererBekannterBank() throws Exception {
		anlegen(haushalt, konto("DEUTSCHE_BANK", null, "Konto", "GIROKONTO", ING_IBAN, null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("iban"))
				.andExpect(jsonPath("$.felder[0].code").value("IbanAndererBank"))
				.andExpect(jsonPath("$.felder[0].parameter.bank").value("ING"));
	}

	/** KA-12: Bei einer anderen Bank darf die IBAN keiner bekannten gehören. */
	@Test
	void ibanEinerBekanntenBankBeiAndererBank() throws Exception {
		anlegen(haushalt, konto(null, "Sparkasse", "Konto", "GIROKONTO", ING_IBAN, null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("iban"))
				.andExpect(jsonPath("$.felder[0].code").value("IbanAndererBank"))
				.andExpect(jsonPath("$.felder[0].parameter.bank").value("ING"));
	}

	/** KA-12: Die Bankleitzahl gehört zu keiner bekannten Bank. */
	@Test
	void ibanGehoertNichtZurGewaehltenBank() throws Exception {
		anlegen(haushalt, konto("ING", null, "Konto", "GIROKONTO", Testibans.deutsch(Testibans.COMMERZBANK, 4L), null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("iban"))
				.andExpect(jsonPath("$.felder[0].code").value("IbanNichtVonBank"))
				.andExpect(jsonPath("$.felder[0].parameter.bank").value("ING"));
	}

	private static String aenderung(long version, String konto) {
		return konto.replaceFirst("\\{", "{\"version\": " + version + ", ");
	}

	private ResultActions aendern(TestHaushalt als, String id, String body) throws Exception {
		return mockMvc.perform(put("/api/finanzen/bankkonten/{id}", id).with(csrf()).with(als.anmeldung())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions loeschen(TestHaushalt als, String id, long version) throws Exception {
		return mockMvc.perform(delete("/api/finanzen/bankkonten/{id}", id).param("version", String.valueOf(version))
				.with(csrf()).with(als.anmeldung()));
	}

	private boolean vorhanden(String id) {
		return jdbc.sql("SELECT count(*) FROM bankkonto WHERE id = ?").param(UUID.fromString(id)).query(Long.class)
				.single() > 0;
	}

	/** Macht das Konto für den Haushalt sichtbar, mit {@code gemeinsam} auch ohne Inhaber (HR-1 bis HR-3). */
	private void freigeben(String id, boolean gemeinsam) {
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE"
				+ (gemeinsam ? ", inhaber_nutzer_id = NULL" : "") + " WHERE id = ?")
				.param(UUID.fromString(id)).update();
	}

	/** KB-1: alle Angaben ändern sich, die Version steigt; ohne Buchungen und Importe ist nichts gesperrt. */
	@Test
	void aendertAlleAngaben() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");
		String neueIban = Testibans.deutsch(Testibans.COMMERZBANK, 4L);

		aendern(haushalt, id, aenderung(0, konto(null, "Commerzbank", "Rücklagen", "TAGESGELD",
				Testibans.eingetippt(neueIban), "1.5").replace("\"EUR\"", "\"CHF\"")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.bank.schluessel").isEmpty())
				.andExpect(jsonPath("$.bank.name").value("Commerzbank"))
				.andExpect(jsonPath("$.name").value("Rücklagen"))
				.andExpect(jsonPath("$.kontotyp").value("TAGESGELD"))
				.andExpect(jsonPath("$.waehrung").value("CHF"))
				.andExpect(jsonPath("$.iban").value(neueIban))
				.andExpect(jsonPath("$.zinssatz").value("1.50"))
				.andExpect(jsonPath("$.inhaberId").value(haushalt.nutzerId().toString()))
				.andExpect(jsonPath("$.sichtbarFuerHaushalt").value(false))
				.andExpect(jsonPath("$.waehrungAenderbar").value(true))
				.andExpect(jsonPath("$.ibanAenderbar").value(true))
				.andExpect(jsonPath("$.anzahlBuchungen").value(0));

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.name").value("Rücklagen"))
				.andExpect(jsonPath("$.version").value(1));
	}

	/** Die eigene IBAN in anderer Schreibweise ist nicht „vergeben“. */
	@Test
	void aendernMitEigenerIban() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");

		aendern(haushalt, id, aenderung(0, konto("ING", null, "Neu", "GIROKONTO", Testibans.eingetippt(ING_IBAN),
				null)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.iban").value(ING_IBAN));
	}

	@Test
	void aendernAufVergebeneIban() throws Exception {
		angelegt(haushalt, girokonto(ING_IBAN));
		String zweite = Testibans.deutsch(Testibans.ING, 2L);
		String id = JsonPath.read(angelegt(haushalt, girokonto(zweite)), "$.id");

		aendern(haushalt, id, aenderung(0, girokonto(ING_IBAN)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder", hasSize(1)))
				.andExpect(jsonPath("$.felder[0].feld").value("iban"))
				.andExpect(jsonPath("$.felder[0].code").value("IbanVergeben"));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.iban").value(zweite))
				.andExpect(jsonPath("$.version").value(0));
	}

	/** KB-1: dieselben Prüfungen wie beim Anlegen, Feldregeln wie Regeln über mehrere Felder und gegen den Katalog. */
	@Test
	void aendernPrueftWieAnlegen() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");

		aendern(haushalt, id, aenderung(0, konto("ING", null, " ", "GIROKONTO", ING_IBAN, null)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("name"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
		aendern(haushalt, id, aenderung(0, konto("ING", null, "Konto", "GIROKONTO", ING_IBAN, "0.5")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].code").value("KeinZinssatzBeimGirokonto"));
		aendern(haushalt, id, aenderung(0, konto("DEUTSCHE_BANK", null, "Konto", "GIROKONTO", ING_IBAN, null)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].code").value("IbanAndererBank"));
		aendern(haushalt, id, girokonto(ING_IBAN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("version"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	@Test
	void aendernMitVeralteterVersionKonflikt() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");
		aendern(haushalt, id, aenderung(0, konto("ING", null, "Erste", "GIROKONTO", ING_IBAN, null)))
				.andExpect(status().isOk());

		aendern(haushalt, id, aenderung(0, konto("ING", null, "Zweite", "GIROKONTO", ING_IBAN, null)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.name").value("Erste"));
	}

	/** KB-6: Nach dem Löschen bleibt keine Zeile des Kontos übrig. */
	@Test
	void loeschtKonto() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");

		loeschen(haushalt, id, 0).andExpect(status().isNoContent());

		assertThat(vorhanden(id)).isFalse();
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isNotFound());
		loeschen(haushalt, id, 0).andExpect(status().isNotFound());
		// Die IBAN ist wieder frei.
		anlegen(haushalt, girokonto(ING_IBAN)).andExpect(status().isCreated());
	}

	@Test
	void loeschenMitVeralteterVersionKonflikt() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");
		aendern(haushalt, id, aenderung(0, konto("ING", null, "Geändert", "GIROKONTO", ING_IBAN, null)))
				.andExpect(status().isOk());

		loeschen(haushalt, id, 0)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
		assertThat(vorhanden(id)).isTrue();
	}

	/** Pflicht-Test zur Trennung der Haushalte: Ein fremdes Konto lässt sich weder ändern noch löschen. */
	@Test
	void kontoEinesAnderenHaushaltsNichtAenderbar() throws Exception {
		String id = JsonPath.read(angelegt(haushalt, girokonto(ING_IBAN)), "$.id");
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		aendern(fremder, id, aenderung(0, girokonto(ING_IBAN)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		loeschen(fremder, id, 0)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"));
		assertThat(vorhanden(id)).isTrue();
	}

	/** KA-9: Ein privates Konto eines anderen Mitglieds gibt es auch beim Ändern und Löschen nicht. */
	@Test
	void privatesKontoEinesAnderenMitgliedsNichtAenderbar() throws Exception {
		String id = JsonPath.read(angelegt(haushalt.weiteresMitglied(jdbc), girokonto(ING_IBAN)), "$.id");

		aendern(haushalt, id, aenderung(0, girokonto(ING_IBAN))).andExpect(status().isNotFound());
		loeschen(haushalt, id, 0).andExpect(status().isNotFound());
		assertThat(vorhanden(id)).isTrue();
	}

	/**
	 * HR-2, HR-3: Ein für den Haushalt sichtbares eigenes Konto eines anderen sehen die anderen nur an, mit dem
	 * Vornamen des Inhabers für „Konto von Erika“.
	 */
	@Test
	void sichtbaresKontoEinesAnderenMitgliedsNurFuerInhaber() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		when(identitaetsanbieter.vornameLesen(anderes.nutzerId())).thenReturn(Optional.of("Erika"));
		String id = JsonPath.read(angelegt(anderes, girokonto(ING_IBAN)), "$.id");
		freigeben(id, false);

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.inhaberId").value(anderes.nutzerId().toString()))
				.andExpect(jsonPath("$.inhaberVorname").value("Erika"))
				.andExpect(jsonPath("$.bearbeitbar").value(false));
		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[0].bankkonten[0].inhaberVorname").value("Erika"))
				.andExpect(jsonPath("$[0].bankkonten[0].bearbeitbar").value(false));
		// Der Inhaber sieht sein eigenes Konto ohne Namen, Keycloak wird dafür nicht gefragt.
		clearInvocations(identitaetsanbieter);
		mockMvc.perform(get("/api/finanzen/bankkonten").with(anderes.anmeldung()))
				.andExpect(jsonPath("$[0].bankkonten[0].inhaberVorname").isEmpty())
				.andExpect(jsonPath("$[0].bankkonten[0].bearbeitbar").value(true));
		verifyNoInteractions(identitaetsanbieter);
		aendern(haushalt, id, aenderung(0, girokonto(ING_IBAN)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		loeschen(haushalt, id, 0)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NUR_FUER_INHABER"));
		assertThat(vorhanden(id)).isTrue();
		// Der Inhaber selbst darf.
		aendern(anderes, id, aenderung(0, girokonto(ING_IBAN))).andExpect(status().isOk());
	}

	/** HR-1: Ein gemeinsames Konto dürfen alle im Haushalt bearbeiten und löschen. */
	@Test
	void gemeinsamesKontoAendernUndLoeschenAlle() throws Exception {
		String id = JsonPath.read(angelegt(haushalt.weiteresMitglied(jdbc), girokonto(ING_IBAN)), "$.id");
		freigeben(id, true);

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.inhaberVorname").isEmpty())
				.andExpect(jsonPath("$.bearbeitbar").value(true));

		aendern(haushalt, id, aenderung(0, konto("ING", null, "Gemeinsam", "GIROKONTO", ING_IBAN, null)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Gemeinsam"))
				.andExpect(jsonPath("$.inhaberId").isEmpty())
				.andExpect(jsonPath("$.sichtbarFuerHaushalt").value(true));
		loeschen(haushalt, id, 1).andExpect(status().isNoContent());
		assertThat(vorhanden(id)).isFalse();
	}

	/** Steht der Inhaber nicht (mehr) in Keycloak, fehlt nur der Name; das Konto bleibt lesbar. */
	@Test
	void inhaberOhneVornamen() throws Exception {
		String id = JsonPath.read(angelegt(haushalt.weiteresMitglied(jdbc), girokonto(ING_IBAN)), "$.id");
		freigeben(id, false);

		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.inhaberVorname").isEmpty())
				.andExpect(jsonPath("$.bearbeitbar").value(false));
	}

	/** Den Vornamen kennt nur Keycloak: Antwortet es nicht, liefern Liste und Kontoseite 503. */
	@Test
	void keycloakNichtErreichbar() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		when(identitaetsanbieter.vornameLesen(anderes.nutzerId()))
				.thenThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")));
		String id = JsonPath.read(angelegt(anderes, girokonto(ING_IBAN)), "$.id");
		freigeben(id, false);

		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("KEYCLOAK_NICHT_ERREICHBAR"));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("KEYCLOAK_NICHT_ERREICHBAR"));
	}

	/**
	 * Auf Keycloak warten Liste und Kontoseite ohne offene Transaktion, damit ein langsames Keycloak keine Verbindung
	 * aus dem Pool belegt.
	 */
	@Test
	void keycloakOhneOffeneTransaktion() throws Exception {
		var anderes = haushalt.weiteresMitglied(jdbc);
		List<Boolean> transaktionOffen = new CopyOnWriteArrayList<>();
		when(identitaetsanbieter.vornameLesen(anderes.nutzerId())).thenAnswer(aufruf -> {
			transaktionOffen.add(TransactionSynchronizationManager.isActualTransactionActive());
			return Optional.of("Erika");
		});
		String id = JsonPath.read(angelegt(anderes, girokonto(ING_IBAN)), "$.id");
		freigeben(id, false);

		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[0].bankkonten[0].inhaberVorname").value("Erika"));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", id).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.inhaberVorname").value("Erika"));
		assertThat(transaktionOffen).containsExactly(false, false);
	}

	@Test
	void ohneGebuchteKomponenteAnlegenVerboten() throws Exception {
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		anlegen(ohne, girokonto(ING_IBAN))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

}
