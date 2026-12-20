package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.Kontoangaben;
import de.bochmann.haushaltsbuch.KeycloakTest;
import de.bochmann.haushaltsbuch.anmeldung.EmailBereitsVergebenException;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.PasswortAbgelehntException;
import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakAdminClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Admin API ({@link KeycloakIdentitaetsanbieter}) gegen einen echten Keycloak mit unserem Realm. */
@KeycloakTest
class KeycloakAdminApiTests {

	private static final String PASSWORT = "Geheim123!";

	@Autowired
	private Identitaetsanbieter identitaetsanbieter;

	@Autowired
	private ClientRegistrationRepository clientRegistrations;

	@Autowired
	private MockMvc mockMvc;

	/** Ohne den Scope antwortet die Admin API ab Keycloak 26.8.2 mit 401 (#113). */
	@Test
	void fordertDenScopeDerAdminApiAn() {
		assertThat(clientRegistrations.findByRegistrationId(KeycloakAdminClient.CLIENT_REGISTRATION_ID).getScopes())
				.containsExactly("kc-admin-api");
	}

	@Test
	void legtKontoAnUndLoeschtEs() {
		String email = neueEmail();
		UUID id = identitaetsanbieter.benutzerAnlegen(email, PASSWORT, "Max", "Muster");

		identitaetsanbieter.benutzerLoeschen(id);

		// Ein schon gelöschtes Konto gilt als gelöscht (404 von Keycloak, #16).
		identitaetsanbieter.benutzerLoeschen(id);
		// Die E-Mail ist wieder frei, das Konto also wirklich weg.
		UUID neu = identitaetsanbieter.benutzerAnlegen(email, PASSWORT, "Max", "Muster");
		identitaetsanbieter.benutzerLoeschen(neu);
	}

	@Test
	void liestKonto() {
		String email = neueEmail();
		UUID id = identitaetsanbieter.benutzerAnlegen(email, PASSWORT, "Max", "Muster");
		try {
			assertThat(identitaetsanbieter.kontoLesen(id)).isEqualTo(new Kontoangaben(email, "Max", "Muster"));
		}
		finally {
			identitaetsanbieter.benutzerLoeschen(id);
		}
		assertThatThrownBy(() -> identitaetsanbieter.kontoLesen(id)).isInstanceOf(IllegalStateException.class);
	}

	/** Konto nur in Keycloak, ohne Nutzer und Haushalt im Backend (#179). */
	@Test
	void anmeldungMitKontoOhneHaushaltAbgewiesen() throws Exception {
		String email = neueEmail();
		UUID id = identitaetsanbieter.benutzerAnlegen(email, PASSWORT, "Max", "Muster");
		try {
			mockMvc.perform(post("/api/anmeldung").with(csrf())
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"email\": \"%s\", \"passwort\": \"%s\"}".formatted(email, PASSWORT)))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("KONTO_UNVOLLSTAENDIG"));
		}
		finally {
			identitaetsanbieter.benutzerLoeschen(id);
		}
	}

	@Test
	void vergebeneEmailAbgelehnt() {
		String email = neueEmail();
		UUID id = identitaetsanbieter.benutzerAnlegen(email, PASSWORT, "Max", "Muster");
		try {
			assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen(email, PASSWORT, "Erika", "Muster"))
					.isInstanceOf(EmailBereitsVergebenException.class);
		}
		finally {
			identitaetsanbieter.benutzerLoeschen(id);
		}
	}

	/**
	 * Ohne Großbuchstaben und Sonderzeichen (Richtlinie im Realm): Keycloak nennt nur die erste verletzte Regel, mit
	 * einem Message-Key, den {@link KeycloakPasswortrichtlinie} kennt.
	 */
	@Test
	void passwortGegenRichtlinieAbgelehnt() {
		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen(neueEmail(), "geheim123", "Max", "Muster"))
				.isInstanceOfSatisfying(PasswortAbgelehntException.class, e -> assertThat(e.regel())
						.isEqualTo(new Passwortregel("Grossbuchstaben", Map.of("min", 1))));
	}

	/** Gleiches Passwort wie E-Mail-Adresse: eine Regel ohne Parameter. */
	@Test
	void passwortGleichEmailAlsFeldfehler() {
		String email = neueEmail();

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen(email, email, "Max", "Muster"))
				.isInstanceOfSatisfying(PasswortAbgelehntException.class, e -> assertThat(e.regel())
						.isEqualTo(new Passwortregel("NichtEmail", Map.of())));
	}

	/** Braucht die Rolle {@code view-realm} des Service Accounts (Realm-Export). */
	@Test
	void liestPasswortrichtlinieDesRealms() throws Exception {
		mockMvc.perform(get("/api/nutzer/passwortrichtlinie"))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"regeln": [
						  {"code": "Size", "parameter": {"min": 8}},
						  {"code": "NichtEmail", "parameter": {}},
						  {"code": "Ziffern", "parameter": {"min": 1}},
						  {"code": "Grossbuchstaben", "parameter": {"min": 1}},
						  {"code": "Kleinbuchstaben", "parameter": {"min": 1}},
						  {"code": "Sonderzeichen", "parameter": {"min": 1}},
						  {"code": "PasswortHistorie", "parameter": {"anzahl": 3}}
						]}
						""", JsonCompareMode.STRICT));
	}

	private static String neueEmail() {
		return "admin-api-" + UUID.randomUUID() + "@example.org";
	}

}
