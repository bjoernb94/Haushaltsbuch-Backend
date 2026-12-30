package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException;
import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException.Grund;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokenClient;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Eigener, frischer Kontext: {@code csrf()} aus spring-security-test ersetzt das CSRF-Repository
 * im geteilten Kontext dauerhaft, danach würde hier kein echtes Cookie mehr gesetzt. Das Ersatz-Repository speichert
 * das Token zudem in der Session; ob eine Anfrage eine Session anlegt, lässt sich deshalb auch nur hier prüfen.
 */
@IntegrationTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class CsrfCookieTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private KeycloakTokenClient tokenClient;

	@Test
	void xsrfCookieSchonBeimErstenGet() throws Exception {
		// Die SPA braucht das Token vor ihrem ersten POST (Anmeldung, Registrierung).
		mockMvc.perform(get("/actuator/health"))
				.andExpect(cookie().exists("XSRF-TOKEN"));
		// Auch die 401 beim Prüfen, ob der Nutzer angemeldet ist, liefert das Cookie.
		mockMvc.perform(get("/api/haushalt"))
				.andExpect(status().isUnauthorized())
				.andExpect(cookie().exists("XSRF-TOKEN"));
	}

	/**
	 * Abgewiesene und öffentliche Anfragen ohne Anmeldung legen keine Session an (#400): Sonst schriebe jede Anfrage
	 * ohne Cookie eine Zeile in {@code spring_session}.
	 */
	@Test
	void ohneAnmeldungKeineSession() throws Exception {
		mockMvc.perform(get("/api/haushalt"))
				.andExpect(status().isUnauthorized())
				.andExpect(cookie().doesNotExist("SESSION"));
		mockMvc.perform(post("/api/haushalt").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden())
				.andExpect(cookie().doesNotExist("SESSION"));
		mockMvc.perform(get("/api/nutzer/passwortrichtlinie"))
				.andExpect(cookie().doesNotExist("SESSION"));
	}

	@Test
	void gescheiterteAnmeldungOhneSession() throws Exception {
		when(tokenClient.anmelden("max@example.org", "Falsch123!"))
				.thenThrow(new AnmeldungFehlgeschlagenException(Grund.UNGUELTIG, "Invalid user credentials"));
		Cookie xsrf = mockMvc.perform(get("/actuator/health")).andReturn().getResponse().getCookie("XSRF-TOKEN");

		mockMvc.perform(post("/api/anmeldung").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\": \"max@example.org\", \"passwort\": \"Falsch123!\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(cookie().doesNotExist("SESSION"));
	}

}
