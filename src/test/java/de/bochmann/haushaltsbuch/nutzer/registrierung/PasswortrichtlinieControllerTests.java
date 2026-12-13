package de.bochmann.haushaltsbuch.nutzer.registrierung;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class PasswortrichtlinieControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private Identitaetsanbieter identitaetsanbieter;

	/** Öffentlich, die Registrierung läuft ohne Anmeldung. */
	@Test
	void liefertRegelnOhneAnmeldung() throws Exception {
		when(identitaetsanbieter.passwortregeln()).thenReturn(List.of(
				new Passwortregel("Size", Map.of("min", 12)),
				new Passwortregel("NichtEmail", Map.of())));

		mockMvc.perform(get("/api/nutzer/passwortrichtlinie"))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"regeln": [
						  {"code": "Size", "parameter": {"min": 12}},
						  {"code": "NichtEmail", "parameter": {}}
						]}
						""", JsonCompareMode.STRICT));
	}

	/** Ohne Regeln prüfte die SPA nichts vorab; ein Fehler der Umgebung, kein leeres Ergebnis (#212). */
	@Test
	void ohneRichtlinieFehler() throws Exception {
		when(identitaetsanbieter.passwortregeln()).thenThrow(new IllegalStateException("no password policy"));

		mockMvc.perform(get("/api/nutzer/passwortrichtlinie"))
				.andExpect(status().isInternalServerError())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("INTERNER_FEHLER"));
	}

	@Test
	void keycloakNichtErreichbar() throws Exception {
		when(identitaetsanbieter.passwortregeln())
				.thenThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")));

		mockMvc.perform(get("/api/nutzer/passwortrichtlinie"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("KEYCLOAK_NICHT_ERREICHBAR"));
	}

}
