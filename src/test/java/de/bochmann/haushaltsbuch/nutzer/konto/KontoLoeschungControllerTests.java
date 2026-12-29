package de.bochmann.haushaltsbuch.nutzer.konto;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestSitzung;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException.Grund;
import de.bochmann.haushaltsbuch.anmeldung.GemockteAnmeldung;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltAbfrage;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Konto löschen (#16): Ablauf mit echter Session-Anmeldung gegen den gemockten Token-Endpunkt. */
@IntegrationTest
class KontoLoeschungControllerTests {

	private static final String PASSWORT = "geheim123";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ApplicationContext context;

	@Autowired
	private Identitaetsanbieter identitaetsanbieter;

	@Autowired
	private NutzerRepository nutzerRepository;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private HaushaltAbfrage haushaltAbfrage;

	@Autowired
	private JdbcClient jdbc;

	private final UUID nutzerId = UUID.randomUUID();

	private final String email = "loeschen-" + nutzerId + "@example.org";

	private UUID haushaltId;

	private TestSitzung sitzung;

	/** Registrierter Nutzer mit einem Vertrag, angemeldet; der Haushalt hat auch die Finanzübersicht. */
	@BeforeEach
	void setUp() throws Exception {
		nutzerRepository.save(new Nutzer(nutzerId, Instant.now(), Sprache.DE, Format.DE_DE));
		haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.VERTRAGSUEBERSICHT,
				Komponente.FINANZUEBERSICHT));
		GemockteAnmeldung.nimmtAn(context, email, PASSWORT, nutzerId);
		sitzung = TestSitzung.aus(mockMvc.perform(post("/api/anmeldung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\": \"%s\", \"passwort\": \"%s\"}".formatted(email, PASSWORT)))
				.andExpect(status().isNoContent())
				.andReturn());
		mockMvc.perform(post("/api/vertraege").with(csrf()).with(sitzung)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"anbieter": "Streamingdienst", "bezeichnung": null,
								 "kategorieId": "7cb7a2b8-38a6-432d-8546-03b3d74f76ec", "vertragsnummer": null,
								 "waehrung": "EUR", "preise": [{"gueltigAb": "2024-01-01", "betrag": "13.99"}],
								 "zahlweise": "MONATLICH", "zahlungsweg": "KREDITKARTE",
								 "einmalkosten": [{"bezeichnung": "Gerät", "betrag": "49.99",
								   "faelligAm": "2024-01-01"}],
								 "preissteigerung": null, "preisgarantieBis": null, "erinnerungSonderkuendigung": true,
								 "kuendbar": true, "beginn": "2024-01-01", "laufzeitende": null,
								 "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 1, "gekuendigtZum": null,
								 "notiz": null}
								"""))
				.andExpect(status().isCreated());
	}

	@Test
	void loeschtDatenUndKontoUndBeendetSession() throws Exception {
		loeschen(PASSWORT)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontoGeloescht").value(true));

		assertThat(datenGeloescht()).isTrue();
		verify(identitaetsanbieter).benutzerLoeschen(nutzerId);
		// Nur die Sitzung der Passwortprüfung; die aus der Anmeldung hat Keycloak mit dem Konto beendet.
		GemockteAnmeldung.abgemeldet(context, 1);
		mockMvc.perform(get("/api/haushalt").with(sitzung)).andExpect(status().isUnauthorized());
	}

	/**
	 * #368: Bleibt der Haushalt mit einem weiteren Mitglied, gehen nur die Bankkonten, deren Inhaber das gelöschte
	 * Mitglied war, private und sichtbare. Gemeinsame, die des anderen Mitglieds und die übrigen Daten des Haushalts
	 * bleiben, und das andere Mitglied kann ein Konto mit der IBAN des gelöschten privaten anlegen.
	 */
	@Test
	void weiteresMitgliedBehaeltHaushaltUndGemeinsameKonten() throws Exception {
		var weiteres = new TestHaushalt(nutzerId, haushaltId).weiteresMitglied(jdbc);
		bankkontoAnlegen(sitzung, 1L);
		String sichtbar = bankkontoAnlegen(sitzung, 2L);
		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(sichtbar))
				.update();
		String gemeinsam = bankkontoAnlegen(sitzung, 3L);
		jdbc.sql("UPDATE bankkonto SET inhaber_nutzer_id = NULL, sichtbar_fuer_haushalt = TRUE WHERE id = ?")
				.param(UUID.fromString(gemeinsam)).update();
		String vonWeiterem = bankkontoAnlegen(weiteres.anmeldung(), 4L);

		loeschen(PASSWORT).andExpect(status().isOk());

		assertThat(nutzerRepository.findById(nutzerId)).isEmpty();
		assertThat(haushaltAbfrage.haushaltVon(weiteres.nutzerId())).contains(haushaltId);
		assertThat(vertraege()).isOne();
		assertThat(jdbc.sql("SELECT id FROM bankkonto WHERE haushalt_id = ?").param(haushaltId)
				.query(UUID.class).list())
				.containsExactlyInAnyOrder(UUID.fromString(gemeinsam), UUID.fromString(vonWeiterem));
		// Die IBAN des gelöschten privaten Kontos ist frei, sonst käme IbanVergeben statt 201.
		bankkontoAnlegen(weiteres.anmeldung(), 1L);
	}

	/** Abbruch nach Schritt 1 der Registrierung: Auch ohne Haushalt lässt sich das Konto löschen. */
	@Test
	void loeschtKontoOhneHaushalt() throws Exception {
		UUID ohneHaushalt = UUID.randomUUID();
		String andereEmail = "ohne-haushalt-" + ohneHaushalt + "@example.org";
		nutzerRepository.save(new Nutzer(ohneHaushalt, Instant.now(), Sprache.DE, Format.DE_DE));
		GemockteAnmeldung.nimmtAn(context, andereEmail, PASSWORT, ohneHaushalt);
		var andereSitzung = TestSitzung.aus(mockMvc.perform(post("/api/anmeldung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\": \"%s\", \"passwort\": \"%s\"}".formatted(andereEmail, PASSWORT)))
				.andExpect(status().isNoContent())
				.andReturn());

		mockMvc.perform(post("/api/nutzer/ich/loeschung").with(csrf()).with(andereSitzung)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"passwort\": \"%s\"}".formatted(PASSWORT)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontoGeloescht").value(true));

		assertThat(nutzerRepository.findById(ohneHaushalt)).isEmpty();
		verify(identitaetsanbieter).benutzerLoeschen(ohneHaushalt);
		// Der Haushalt des anderen Nutzers aus setUp bleibt.
		assertThat(haushaltAbfrage.haushaltVon(nutzerId)).contains(haushaltId);
	}

	/** Die Daten sind weg, das Konto bleibt: Antwort sagt es, Log nennt die Keycloak-ID, nicht die E-Mail. */
	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void keycloakScheitertBeimLoeschen(CapturedOutput ausgabe) throws Exception {
		doThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")))
				.when(identitaetsanbieter).benutzerLoeschen(nutzerId);

		loeschen(PASSWORT)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontoGeloescht").value(false));

		assertThat(datenGeloescht()).isTrue();
		// Die Sitzung aus der Anmeldung besteht bei Keycloak noch und wird beendet.
		GemockteAnmeldung.abgemeldet(context, 2);
		mockMvc.perform(get("/api/haushalt").with(sitzung)).andExpect(status().isUnauthorized());
		assertThat(ausgabe.getAll())
				.contains("Konto " + nutzerId + " konnte nach dem Löschen der Daten nicht in Keycloak gelöscht werden")
				.doesNotContain(email);
	}

	/** 400 statt 401, sonst leitete die SPA zur Anmeldung um; die Session bleibt. */
	@Test
	void falschesPasswortLoeschtNichts() throws Exception {
		GemockteAnmeldung.lehntAb(context, email, "falsch", Grund.UNGUELTIG);

		loeschen("falsch")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("passwort"))
				.andExpect(jsonPath("$.felder[0].code").value("PasswortFalsch"));

		assertNichtsGeloescht();
	}

	@Test
	void gesperrtesKontoLoeschtNichts() throws Exception {
		GemockteAnmeldung.lehntAb(context, email, "gesperrt", Grund.GESPERRT);

		loeschen("gesperrt")
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ANMELDUNG_GESPERRT"));

		assertNichtsGeloescht();
	}

	@Test
	void keycloakNichtErreichbarLoeschtNichts() throws Exception {
		GemockteAnmeldung.nichtErreichbar(context, email, "zeitueberschreitung");

		loeschen("zeitueberschreitung")
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("KEYCLOAK_NICHT_ERREICHBAR"));

		assertNichtsGeloescht();
	}

	@Test
	void ohnePasswortUngueltig() throws Exception {
		mockMvc.perform(post("/api/nutzer/ich/loeschung").with(csrf()).with(sitzung)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"passwort\": \"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("passwort"))
				.andExpect(jsonPath("$.felder[0].code").value("NotEmpty"));

		assertNichtsGeloescht();
	}

	/**
	 * Scheitert ein Modul beim Löschen, wird alles zurückgerollt und Keycloak nicht aufgerufen. Hier verweist ein
	 * Vertrag eines anderen Haushalts auf eine eigene Kategorie dieses Haushalts, die das Modul nicht löschen kann.
	 */
	@Test
	void fehlerInEinemModulRolltAllesZurueck() throws Exception {
		UUID eigeneKategorie = UUID.randomUUID();
		jdbc.sql("INSERT INTO vertrag_kategorie (id, haushalt_id, name, reihenfolge) VALUES (?, ?, 'Eigene', 100)")
				.params(eigeneKategorie, haushaltId)
				.update();
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		String fremderVertrag = mockMvc.perform(post("/api/vertraege").with(csrf()).with(fremder.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"anbieter": "Versicherung", "kategorieId": "7cb7a2b8-38a6-432d-8546-03b3d74f76ec",
								 "waehrung": "EUR", "preise": [{"gueltigAb": "2024-01-01", "betrag": "10"}],
								 "zahlweise": "MONATLICH", "einmalkosten": [], "erinnerungSonderkuendigung": true,
								 "kuendbar": false, "beginn": "2024-01-01"}
								"""))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		jdbc.sql("UPDATE vertrag SET kategorie_id = ? WHERE id = ?")
				.params(eigeneKategorie, UUID.fromString(JsonPath.read(fremderVertrag, "$.id")))
				.update();

		loeschen(PASSWORT).andExpect(status().isInternalServerError());

		assertNichtsGeloescht();
	}

	private ResultActions loeschen(String passwort) throws Exception {
		return mockMvc.perform(post("/api/nutzer/ich/loeschung").with(csrf()).with(sitzung)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"passwort\": \"%s\"}".formatted(passwort)));
	}

	/** Girokonto bei der ING mit der Kontonummer in der IBAN, als der angemeldete Nutzer der Anfrage. */
	private String bankkontoAnlegen(RequestPostProcessor als, long kontonummer) throws Exception {
		String antwort = mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf()).with(als)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"bankSchluessel": "ING", "bankName": null, "name": "Konto %d",
								 "kontotyp": "GIROKONTO", "waehrung": "EUR", "iban": "%s", "zinssatz": null}
								""".formatted(kontonummer, Testibans.deutsch(Testibans.ING, kontonummer))))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(antwort, "$.id");
	}

	private boolean datenGeloescht() {
		return nutzerRepository.findById(nutzerId).isEmpty()
				&& haushaltAbfrage.haushaltVon(nutzerId).isEmpty()
				&& vertraege() == 0;
	}

	/** Alles da, Keycloak nicht aufgerufen, die Session gilt weiter. */
	private void assertNichtsGeloescht() throws Exception {
		assertThat(nutzerRepository.findById(nutzerId)).isPresent();
		assertThat(haushaltAbfrage.haushaltVon(nutzerId)).contains(haushaltId);
		assertThat(vertraege()).isOne();
		verify(identitaetsanbieter, never()).benutzerLoeschen(any());
		mockMvc.perform(get("/api/haushalt").with(sitzung)).andExpect(status().isOk());
	}

	private int vertraege() {
		return jdbc.sql("SELECT count(*) FROM vertrag WHERE haushalt_id = ?").param(haushaltId)
				.query(Integer.class).single();
	}

}
