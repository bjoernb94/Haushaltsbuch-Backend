package de.bochmann.haushaltsbuch.nutzer;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fehler.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.shared.security.Anmeldung;
import de.bochmann.haushaltsbuch.shared.security.GemockteAnmeldung;
import de.bochmann.haushaltsbuch.shared.security.KomponentenAbfrage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class RegistrierungControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ApplicationContext context;

	@Autowired
	private NutzerRepository nutzerRepository;

	@Autowired
	private KomponentenAbfrage komponentenAbfrage;

	@Autowired
	private RegistrierungService registrierungService;

	@Autowired
	private Identitaetsanbieter identitaetsanbieter;

	/** Spy aus {@code @IntegrationTest}. */
	@Autowired
	private Anmeldung anmeldung;

	/** Danach direkt angemeldet: Dieselbe Session sieht die gewählten Komponenten des neuen Nutzers. */
	@Test
	void registriertUndMeldetAn() throws Exception {
		UUID id = UUID.randomUUID();
		when(identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim123", "Max", "Muster"))
				.thenReturn(id);
		GemockteAnmeldung.nimmtAn(context, "max@example.org", "geheim123", id);

		MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("max@example.org", "[\"FINANZUEBERSICHT\", \"PORTFOLIO\"]")))
				.andExpect(status().isCreated())
				.andReturn().getRequest().getSession(false);

		assertThat(session).isNotNull();
		mockMvc.perform(get("/api/nutzer/ich/komponenten").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.komponenten").value(containsInAnyOrder("FINANZUEBERSICHT", "PORTFOLIO")));

		assertThat(nutzerRepository.findById(id)).hasValueSatisfying(nutzer ->
				assertThat(nutzer.getAngelegtAm()).isNotNull());
		// Die Komponenten gehören dem bei der Registrierung angelegten Haushalt.
		assertThat(komponentenAbfrage.komponentenVon(id))
				.containsExactlyInAnyOrder(Komponente.FINANZUEBERSICHT, Komponente.PORTFOLIO);
		verify(anmeldung).anmelden(eq("max@example.org"), eq("geheim123"), any(), any());
	}

	/** Name und E-Mail ohne Leerzeichen am Rand, das Passwort unverändert. */
	@Test
	void bereinigtTexteAusserPasswort() throws Exception {
		when(identitaetsanbieter.benutzerAnlegen("rand@example.org", " geheim123 ", "Max", "Muster"))
				.thenReturn(UUID.randomUUID());
		doThrow(new IllegalStateException("ohne Anmeldung")).when(anmeldung).anmelden(any(), any(), any(), any());

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": " rand@example.org ", "passwort": " geheim123 ", "vorname": " Max", "name": "Muster ",
								 "komponenten": ["PORTFOLIO"]}
								"""))
				.andExpect(status().isCreated());

		verify(identitaetsanbieter).benutzerAnlegen("rand@example.org", " geheim123 ", "Max", "Muster");
		verify(anmeldung).anmelden(eq("rand@example.org"), eq(" geheim123 "), any(), any());
	}

	/** Das Log nennt das Konto über die Keycloak-ID, nicht über die E-Mail (#124). */
	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void registrierungGelingtAuchWennAnmeldungScheitert(CapturedOutput ausgabe) throws Exception {
		UUID id = UUID.randomUUID();
		when(identitaetsanbieter.benutzerAnlegen(eq("ohne-anmeldung@example.org"), any(), any(), any()))
				.thenReturn(id);
		doThrow(new IllegalStateException("Keycloak nicht erreichbar"))
				.when(anmeldung).anmelden(eq("ohne-anmeldung@example.org"), any(), any(), any());

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("ohne-anmeldung@example.org", "[\"PORTFOLIO\"]")))
				.andExpect(status().isCreated());

		assertThat(ausgabe.getAll())
				.contains("Konto " + id + " registriert, automatische Anmeldung fehlgeschlagen.")
				.doesNotContain("ohne-anmeldung@example.org");
	}

	@Test
	void ohneCsrfTokenAbgelehnt() throws Exception {
		mockMvc.perform(post("/api/registrierung")
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("ohne-csrf@example.org", "[\"PORTFOLIO\"]")))
				.andExpect(status().isForbidden())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("CSRF_TOKEN_UNGUELTIG"));
	}

	@Test
	void ohneKomponenteUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("leer@example.org", "[]")))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("komponenten"))
				.andExpect(jsonPath("$.felder[0].code").value("NotEmpty"));
	}

	/** {@code null} in der Menge lehnt schon Jackson beim Lesen ab, nicht erst die Validierung. */
	@Test
	void nullAlsKomponenteUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("null@example.org", "[\"PORTFOLIO\", null]")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
		verifyNoInteractions(identitaetsanbieter);
	}

	@Test
	void unbekannteKomponenteUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("unbekannt@example.org", "[\"KALENDER\"]")))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void ungueltigeEmailUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("keine-email", "[\"PORTFOLIO\"]")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("email"))
				.andExpect(jsonPath("$.felder[0].code").value("Email"));
	}

	/** Die Regeln für Passwörter prüft nur Keycloak (ADR 0026), das Backend nur die Höchstlänge. */
	@Test
	void zuLangesPasswortUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "lang@example.org", "passwort": "%s", "vorname": "Max", "name": "Muster",
								 "komponenten": ["PORTFOLIO"]}
								""".formatted("Geheim123!".repeat(26))))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("passwort"))
				.andExpect(jsonPath("$.felder[0].code").value("Size"))
				.andExpect(jsonPath("$.felder[0].parameter.max").value(255))
				.andExpect(jsonPath("$.felder[0].parameter.min").doesNotExist());
		verifyNoInteractions(identitaetsanbieter);
	}

	@Test
	void zuLangerNameUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "lang@example.org", "passwort": "Geheim123!", "vorname": "Max", "name": "%s",
								 "komponenten": ["PORTFOLIO"]}
								""".formatted("x".repeat(256))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("name"))
				.andExpect(jsonPath("$.felder[0].code").value("Size"))
				.andExpect(jsonPath("$.felder[0].parameter.max").value(255));
		verifyNoInteractions(identitaetsanbieter);
	}

	@Test
	void vergebeneEmailKonflikt() throws Exception {
		when(identitaetsanbieter.benutzerAnlegen(eq("vergeben@example.org"), any(), any(), any()))
				.thenThrow(new EmailBereitsVergebenException("vergeben@example.org"));

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("vergeben@example.org", "[\"PORTFOLIO\"]")))
				.andExpect(status().isConflict())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("EMAIL_BEREITS_VERGEBEN"))
				.andExpect(jsonPath("$.detail").value("An account already exists for email address vergeben@example.org."));
	}

	/** Das Konto kann trotzdem angelegt worden sein; das fängt die Anmeldung ab (#179). */
	@Test
	void nichtErreichbaresKeycloakBeimAnlegen() throws Exception {
		when(identitaetsanbieter.benutzerAnlegen(eq("timeout@example.org"), any(), any(), any()))
				.thenThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")));

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("timeout@example.org", "[\"PORTFOLIO\"]")))
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("KEYCLOAK_NICHT_ERREICHBAR"));
	}

	/** Ohne Passwortrichtlinie nähme Keycloak jedes Passwort an: kein Konto, Fehler der Umgebung (#212). */
	@Test
	void ohnePasswortrichtlinieKeineRegistrierung() throws Exception {
		when(identitaetsanbieter.passwortregeln()).thenThrow(new IllegalStateException("no password policy"));

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("ohnerichtlinie@example.org", "[\"PORTFOLIO\"]")))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNER_FEHLER"));
		verify(identitaetsanbieter, never()).benutzerAnlegen(any(), any(), any(), any());
	}

	/** Verstoß gegen die Passwortrichtlinie als Feldfehler, wie eine Feldregel (ADR 0026). */
	@Test
	void abgelehntesPasswortAlsFeldfehler() throws Exception {
		when(identitaetsanbieter.benutzerAnlegen(eq("kurz@example.org"), any(), any(), any()))
				.thenThrow(new PasswortAbgelehntException(new Passwortregel("Size", Map.of("min", 12)),
						"Invalid password: minimum length 12."));

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("kurz@example.org", "[\"PORTFOLIO\"]")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.detail").value("Invalid password: minimum length 12."))
				.andExpect(jsonPath("$.felder.length()").value(1))
				.andExpect(jsonPath("$.felder[0].feld").value("passwort"))
				.andExpect(jsonPath("$.felder[0].code").value("Size"))
				.andExpect(jsonPath("$.felder[0].parameter.min").value(12));
	}

	/** Ablehnungen, die sich keinem Feld zuordnen lassen. */
	@Test
	void abgelehnteRegistrierung() throws Exception {
		when(identitaetsanbieter.benutzerAnlegen(eq("abgelehnt@example.org"), any(), any(), any()))
				.thenThrow(new RegistrierungAbgelehntException("error-invalid-email"));

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("abgelehnt@example.org", "[\"PORTFOLIO\"]")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("REGISTRIERUNG_ABGELEHNT"))
				.andExpect(jsonPath("$.detail").value("error-invalid-email"));
	}

	@Test
	void kontoWirdBeiFehlerBeimSpeichernGeloescht() {
		// Liefert der Identity Provider eine bereits vergebene ID, schlägt das Speichern fehl.
		UUID id = UUID.randomUUID();
		when(identitaetsanbieter.benutzerAnlegen(any(), any(), any(), any())).thenReturn(id);
		var anfrage = new RegistrierungAnfrage("doppelt@example.org", "geheim123", "Max", "Muster",
				Set.of(Komponente.VERTRAGSUEBERSICHT));
		registrierungService.registrieren(anfrage);

		assertThatThrownBy(() -> registrierungService.registrieren(anfrage))
				.isInstanceOf(DataIntegrityViolationException.class);
		verify(identitaetsanbieter).benutzerLoeschen(id);
	}

	/** Der ursprüngliche Fehler kommt durch, der beim Löschen hängt daran (das Konto muss von Hand weg). */
	@Test
	void loeschfehlerHaengtAmUrspruenglichenFehler() {
		UUID id = UUID.randomUUID();
		when(identitaetsanbieter.benutzerAnlegen(any(), any(), any(), any())).thenReturn(id);
		var anfrage = new RegistrierungAnfrage("doppelt-ohne-loeschen@example.org", "geheim123", "Max", "Muster",
				Set.of(Komponente.VERTRAGSUEBERSICHT));
		registrierungService.registrieren(anfrage);
		var loeschfehler = new IllegalStateException("Keycloak nicht erreichbar");
		doThrow(loeschfehler).when(identitaetsanbieter).benutzerLoeschen(id);

		assertThatThrownBy(() -> registrierungService.registrieren(anfrage))
				.isInstanceOf(DataIntegrityViolationException.class)
				.satisfies(e -> assertThat(e.getSuppressed()).containsExactly(loeschfehler));
	}

	private static String anfrage(String email, String komponenten) {
		return """
				{"email": "%s", "passwort": "geheim123", "vorname": "Max", "name": "Muster",
				 "komponenten": %s}
				""".formatted(email, komponenten);
	}

}
