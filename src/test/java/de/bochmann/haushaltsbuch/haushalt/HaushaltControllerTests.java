package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Schritt 2 der Registrierung: Haushalt einrichten. */
@IntegrationTest
class HaushaltControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private HaushaltRepository haushaltRepository;

	@Test
	void richtetHaushaltEinUndGibtKomponentenFrei() throws Exception {
		UUID nutzerId = UUID.randomUUID();
		var nutzer = anmeldung(nutzerId);

		mockMvc.perform(einrichten(nutzer, "\"EUR\"", "[\"VERTRAGSUEBERSICHT\", \"PORTFOLIO\"]"))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "http://localhost/api/haushalt"))
				.andExpect(content().json("""
						{"waehrung": "EUR", "version": 0}
						""", JsonCompareMode.STRICT));

		assertThat(haushaltRepository.findByMitglied(nutzerId)).hasValueSatisfying(haushalt -> {
			assertThat(haushalt.getWaehrung()).isEqualTo(Waehrung.EUR);
			assertThat(haushalt.getAngelegtVon()).isEqualTo(nutzerId);
		});
		mockMvc.perform(get("/api/nutzer/ich/komponenten").with(nutzer))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"komponenten": ["VERTRAGSUEBERSICHT", "PORTFOLIO"], "version": 0}
						""", JsonCompareMode.STRICT));
		mockMvc.perform(get("/api/vertraege").with(nutzer)).andExpect(status().isOk());
	}

	/** Ohne Haushalt keine Komponenten: Fachbereiche bleiben gesperrt. */
	@Test
	void ohneHaushaltKeinZugriffAufFachbereiche() throws Exception {
		mockMvc.perform(get("/api/vertraege").with(anmeldung(UUID.randomUUID())))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	@Test
	void schonVorhandenerHaushaltKonflikt() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(einrichten(haushalt.anmeldung(), "\"EUR\"", "[\"VERTRAGSUEBERSICHT\"]"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));

		mockMvc.perform(get("/api/nutzer/ich/komponenten").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.komponenten").value(contains("PORTFOLIO")));
	}

	@Test
	void ohneKomponenteUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"EUR\"", "[]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("komponenten"))
				.andExpect(jsonPath("$.felder[0].code").value("NotEmpty"));
	}

	/** {@code null} in der Menge lehnt schon Jackson beim Lesen ab, nicht erst die Validierung. */
	@Test
	void nullAlsKomponenteUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"EUR\"", "[\"PORTFOLIO\", null]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void unbekannteKomponenteUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"EUR\"", "[\"KALENDER\"]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	/** Unbekannte Währung als Feldfehler, nicht als unlesbare Anfrage (ADR 0030). */
	@Test
	void unbekannteWaehrungUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"USD\"", "[\"PORTFOLIO\"]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("waehrung"))
				.andExpect(jsonPath("$.felder[0].code").value("ErlaubteWaehrung"));
	}

	@Test
	void ohneWaehrungUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "null", "[\"PORTFOLIO\"]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("waehrung"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	@Test
	void ohneAnmeldungNichtErlaubt() throws Exception {
		mockMvc.perform(post("/api/haushalt").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"waehrung\": \"EUR\", \"komponenten\": [\"PORTFOLIO\"]}"))
				.andExpect(status().isUnauthorized());
	}

	private static RequestPostProcessor anmeldung(UUID nutzerId) {
		return oidcLogin().idToken(token -> token.subject(nutzerId.toString()));
	}

	private static MockHttpServletRequestBuilder einrichten(RequestPostProcessor nutzer, String waehrung,
			String komponenten) {
		return post("/api/haushalt").with(csrf()).with(nutzer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"waehrung\": %s, \"komponenten\": %s}".formatted(waehrung, komponenten));
	}

}
