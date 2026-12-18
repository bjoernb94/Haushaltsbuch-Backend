package de.bochmann.haushaltsbuch.nutzer.konto;

import de.bochmann.haushaltsbuch.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ProfilControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private NutzerRepository nutzerRepository;

	private UUID nutzerId;

	@BeforeEach
	void nutzerAnlegen() {
		nutzerId = UUID.randomUUID();
		nutzerRepository.save(new Nutzer(nutzerId, Instant.now(), Sprache.DE, Format.DE_DE));
	}

	/** Name und E-Mail aus dem Token, Sprache, Format und Version aus der Datenbank. */
	@Test
	void liefertProfilAusAnmeldungUndDatenbank() throws Exception {
		mockMvc.perform(get("/api/nutzer/ich").with(angemeldet()))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"vorname": "Max", "name": "Muster", "email": "max@example.org",
						 "sprache": "de", "format": "de-DE", "version": 0}
						""", JsonCompareMode.STRICT));
	}

	@Test
	void fehlendeAngabeIstEinFehlerStattNull() throws Exception {
		mockMvc.perform(get("/api/nutzer/ich").with(oidcLogin().idToken(token -> token
						.subject(nutzerId.toString())
						.claim("family_name", "Muster")
						.claim("email", "max@example.org"))))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNER_FEHLER"));
	}

	@Test
	void ohneAnmeldungNichtErlaubt() throws Exception {
		mockMvc.perform(get("/api/nutzer/ich")).andExpect(status().isUnauthorized());
	}

	/** Ein Token ohne gültiges {@code sub} (hier keine UUID) gilt als nicht angemeldet ({@code @NutzerId}). */
	@Test
	void tokenOhneGueltigeNutzerIdNichtAngemeldet() throws Exception {
		mockMvc.perform(get("/api/nutzer/ich").with(oidcLogin().idToken(token -> token
						.subject("keine-uuid")
						.claim("given_name", "Max")
						.claim("family_name", "Muster")
						.claim("email", "max@example.org"))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("NICHT_ANGEMELDET"));
	}

	@Test
	void spracheAendern() throws Exception {
		mockMvc.perform(put("/api/nutzer/ich/sprache").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sprache": "en", "version": 0}
								"""))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"vorname": "Max", "name": "Muster", "email": "max@example.org",
						 "sprache": "en", "format": "de-DE", "version": 1}
						""", JsonCompareMode.STRICT));

		assertThat(nutzerRepository.findById(nutzerId)).hasValueSatisfying(nutzer ->
				assertThat(nutzer.getSprache()).isEqualTo(Sprache.EN));
	}

	@Test
	void formatAendern() throws Exception {
		mockMvc.perform(put("/api/nutzer/ich/format").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"format": "en-US", "version": 0}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sprache").value("de"))
				.andExpect(jsonPath("$.format").value("en-US"))
				.andExpect(jsonPath("$.version").value(1));

		assertThat(nutzerRepository.findById(nutzerId)).hasValueSatisfying(nutzer ->
				assertThat(nutzer.getFormat()).isEqualTo(Format.EN_US));
	}

	@Test
	void gleicheSpracheAendertVersionNicht() throws Exception {
		mockMvc.perform(put("/api/nutzer/ich/sprache").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sprache": "de", "version": 0}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(0));
	}

	/** Die Version gilt für Sprache und Format zusammen, wie beim Haushalt. */
	@Test
	void veralteteVersionIstKonflikt() throws Exception {
		mockMvc.perform(put("/api/nutzer/ich/sprache").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sprache": "en", "version": 0}
								"""))
				.andExpect(status().isOk());

		mockMvc.perform(put("/api/nutzer/ich/format").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"format": "en-GB", "version": 0}
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));

		assertThat(nutzerRepository.findById(nutzerId)).hasValueSatisfying(nutzer ->
				assertThat(nutzer.getFormat()).isEqualTo(Format.DE_DE));
	}

	/** Unbekannte Werte sind Feldfehler, nicht {@code ANFRAGE_UNGUELTIG}; auch der Name der Konstante gilt nicht. */
	@Test
	void unbekannteWerteUngueltig() throws Exception {
		mockMvc.perform(put("/api/nutzer/ich/sprache").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sprache": "EN", "version": 0}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("sprache"))
				.andExpect(jsonPath("$.felder[0].code").value("ErlaubteSprache"));

		mockMvc.perform(put("/api/nutzer/ich/format").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"format": "DE_DE", "version": 0}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("format"))
				.andExpect(jsonPath("$.felder[0].code").value("ErlaubtesFormat"));
	}

	@Test
	void ohneVersionUngueltig() throws Exception {
		mockMvc.perform(put("/api/nutzer/ich/sprache").with(angemeldet()).with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sprache": "en"}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.felder[0].feld").value("version"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	@Test
	void ohneCsrfTokenAbgelehnt() throws Exception {
		mockMvc.perform(put("/api/nutzer/ich/sprache").with(angemeldet())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"sprache": "en", "version": 0}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("CSRF_TOKEN_UNGUELTIG"));
	}

	private OidcLoginRequestPostProcessor angemeldet() {
		return oidcLogin().idToken(token -> token
				.subject(nutzerId.toString())
				.claim("given_name", "Max")
				.claim("family_name", "Muster")
				.claim("email", "max@example.org"));
	}

}
