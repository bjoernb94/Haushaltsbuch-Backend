package de.bochmann.haushaltsbuch.nutzer.registrierung;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestSitzung;
import de.bochmann.haushaltsbuch.anmeldung.Anmeldung;
import de.bochmann.haushaltsbuch.anmeldung.EmailBereitsVergebenException;
import de.bochmann.haushaltsbuch.anmeldung.GemockteAnmeldung;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.PasswortAbgelehntException;
import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;
import de.bochmann.haushaltsbuch.anmeldung.RegistrierungAbgelehntException;
import de.bochmann.haushaltsbuch.nutzer.konto.Format;
import de.bochmann.haushaltsbuch.nutzer.konto.NutzerRepository;
import de.bochmann.haushaltsbuch.nutzer.konto.Sprache;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltAbfrage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
	private HaushaltAbfrage haushaltAbfrage;

	@Autowired
	private RegistrierungService registrierungService;

	@Autowired
	private Identitaetsanbieter identitaetsanbieter;

	/** Spy aus {@code @IntegrationTest}. */
	@Autowired
	private Anmeldung anmeldung;

	/**
	 * Danach direkt angemeldet, aber noch ohne Haushalt: Die SPA erkennt an {@code KEIN_HAUSHALT}, dass sie Schritt 2
	 * zeigen muss.
	 */
	@Test
	void registriertUndMeldetAn() throws Exception {
		UUID id = UUID.randomUUID();
		when(identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim123", "Max", "Muster"))
				.thenReturn(id);
		GemockteAnmeldung.nimmtAn(context, "max@example.org", "geheim123", id);

		TestSitzung sitzung = TestSitzung.aus(mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("max@example.org", "en", "en-US")))
				.andExpect(status().isCreated())
				.andReturn());

		mockMvc.perform(get("/api/haushalt").with(sitzung))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("KEIN_HAUSHALT"));

		assertThat(nutzerRepository.findById(id)).hasValueSatisfying(nutzer -> {
			assertThat(nutzer.getAngelegtAm()).isNotNull();
			assertThat(nutzer.getSprache()).isEqualTo(Sprache.EN);
			assertThat(nutzer.getFormat()).isEqualTo(Format.EN_US);
		});
		assertThat(haushaltAbfrage.haushaltVon(id)).isEmpty();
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
								 "sprache": " en ", "format": " en-US "}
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
						.content(anfrage("ohne-anmeldung@example.org")))
				.andExpect(status().isCreated());

		assertThat(ausgabe.getAll())
				.contains("Konto " + id + " registriert, automatische Anmeldung fehlgeschlagen.")
				.doesNotContain("ohne-anmeldung@example.org");
	}

	@Test
	void ohneCsrfTokenAbgelehnt() throws Exception {
		mockMvc.perform(post("/api/registrierung")
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("ohne-csrf@example.org")))
				.andExpect(status().isForbidden())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("CSRF_TOKEN_UNGUELTIG"));
	}

	@Test
	void ungueltigeEmailUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("keine-email")))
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
								{"email": "lang@example.org", "passwort": "%s", "vorname": "Max", "name": "Muster", "sprache": "de", "format": "de-DE"}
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
								{"email": "lang@example.org", "passwort": "Geheim123!", "vorname": "Max", "name": "%s", "sprache": "de", "format": "de-DE"}
								""".formatted("x".repeat(256))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("name"))
				.andExpect(jsonPath("$.felder[0].code").value("Size"))
				.andExpect(jsonPath("$.felder[0].parameter.max").value(255));
		verifyNoInteractions(identitaetsanbieter);
	}

	/** Unbekannte Werte sind Feldfehler mit den erlaubten Tags, nicht {@code ANFRAGE_UNGUELTIG}. */
	@Test
	void unbekannteSpracheUndFormatUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("sprache@example.org", "fr", "de_DE")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'sprache')].code").value("ErlaubteSprache"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'sprache')].parameter.sprachen[*]").value(contains("de", "en")))
				.andExpect(jsonPath("$.felder[?(@.feld == 'format')].code").value("ErlaubtesFormat"))
				.andExpect(jsonPath("$.felder[?(@.feld == 'format')].parameter.formate[*]")
						.value(contains("de-DE", "en-GB", "en-US")));
		verifyNoInteractions(identitaetsanbieter);
	}

	@Test
	void ohneSpracheUndFormatUngueltig() throws Exception {
		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "ohne@example.org", "passwort": "geheim123", "vorname": "Max", "name": "Muster"}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[*].feld").value(containsInAnyOrder("sprache", "format")))
				.andExpect(jsonPath("$.felder[*].code").value(contains("NotNull", "NotNull")));
		verifyNoInteractions(identitaetsanbieter);
	}

	@Test
	void vergebeneEmailKonflikt() throws Exception {
		when(identitaetsanbieter.benutzerAnlegen(eq("vergeben@example.org"), any(), any(), any()))
				.thenThrow(new EmailBereitsVergebenException("vergeben@example.org"));

		mockMvc.perform(post("/api/registrierung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(anfrage("vergeben@example.org")))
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
						.content(anfrage("timeout@example.org")))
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
						.content(anfrage("ohnerichtlinie@example.org")))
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
						.content(anfrage("kurz@example.org")))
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
						.content(anfrage("abgelehnt@example.org")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("REGISTRIERUNG_ABGELEHNT"))
				.andExpect(jsonPath("$.detail").value("error-invalid-email"));
	}

	@Test
	void kontoWirdBeiFehlerBeimSpeichernGeloescht() {
		// Liefert der Identity Provider eine bereits vergebene ID, schlägt das Speichern fehl.
		UUID id = UUID.randomUUID();
		when(identitaetsanbieter.benutzerAnlegen(any(), any(), any(), any())).thenReturn(id);
		var anfrage = new RegistrierungAnfrage("doppelt@example.org", "geheim123", "Max", "Muster", "de", "de-DE");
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
		var anfrage = new RegistrierungAnfrage("doppelt-ohne-loeschen@example.org", "geheim123", "Max", "Muster", "de", "de-DE");
		registrierungService.registrieren(anfrage);
		var loeschfehler = new IllegalStateException("Keycloak nicht erreichbar");
		doThrow(loeschfehler).when(identitaetsanbieter).benutzerLoeschen(id);

		assertThatThrownBy(() -> registrierungService.registrieren(anfrage))
				.isInstanceOf(DataIntegrityViolationException.class)
				.satisfies(e -> assertThat(e.getSuppressed()).containsExactly(loeschfehler));
	}

	private static String anfrage(String email) {
		return anfrage(email, "de", "de-DE");
	}

	private static String anfrage(String email, String sprache, String format) {
		return """
				{"email": "%s", "passwort": "geheim123", "vorname": "Max", "name": "Muster", "sprache": "%s", "format": "%s"}
				""".formatted(email, sprache, format);
	}

}
