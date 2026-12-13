package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestNutzer;
import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException;
import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException.Grund;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakRealm;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakRealmMock;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokenClient;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokens;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.result.PrintingResultHandler;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Restzeit der Sitzung in den Headern, {@code POST /api/sitzung/verlaengern} und dass {@code /actuator/**} die
 * Session nicht anfasst (#217).
 */
@IntegrationTest
class SitzungControllerTests {

	private static final String ANFRAGE = """
			{"email": "max@example.org", "passwort": "Geheim123!"}
			""";

	/** {@code server.servlet.session.timeout}, Standard von Boot. */
	private static final long SESSION_TIMEOUT = 1800;

	private static final long SITZUNG_MAX = KeycloakRealmMock.SITZUNG_HOECHSTDAUER.toSeconds();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private KeycloakTokenClient tokenClient;

	@Autowired
	private KeycloakRealm keycloakRealm;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void anmeldungLiefertRestzeit() throws Exception {
		MvcResult ergebnis = anmeldenMitErgebnis(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));

		assertThat(rest(ergebnis)).isCloseTo(SESSION_TIMEOUT, within(2L));
		assertThat(maxRest(ergebnis)).isCloseTo(SITZUNG_MAX, within(2L));
	}

	@Test
	void jedeAntwortUnterApiLiefertRestzeit() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));

		MvcResult ergebnis = mockMvc.perform(get("/api/haushalt").session(session))
				.andExpect(status().isOk())
				.andReturn();

		assertThat(rest(ergebnis)).isCloseTo(SESSION_TIMEOUT, within(2L));
		assertThat(maxRest(ergebnis)).isCloseTo(SITZUNG_MAX, within(2L));
	}

	/** Auch Fehlerantworten: Die Session besteht danach weiter. */
	@Test
	void fehlerantwortLiefertRestzeit() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));

		mockMvc.perform(get("/api/gibt-es-nicht").session(session))
				.andExpect(status().isNotFound())
				.andExpect(header().exists(SitzungRestzeitFilter.REST))
				.andExpect(header().exists(SitzungRestzeitFilter.MAX_REST));
	}

	/** Das Refresh Token beginnt nur mit einer Erneuerung neu und kann daher früher ablaufen als die Session. */
	@Test
	void refreshTokenBegrenztRestzeit() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(1500));

		MvcResult ergebnis = mockMvc.perform(get("/api/haushalt").session(session)).andReturn();

		assertThat(rest(ergebnis)).isCloseTo(1500, within(2L));
	}

	@Test
	void ohneSessionKeineRestzeit() throws Exception {
		mockMvc.perform(get("/api/haushalt"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().doesNotExist(SitzungRestzeitFilter.REST))
				.andExpect(header().doesNotExist(SitzungRestzeitFilter.MAX_REST));
	}

	@Test
	void nachAbmeldungKeineRestzeit() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));

		mockMvc.perform(post("/api/abmeldung").with(csrf()).session(session))
				.andExpect(status().isNoContent())
				.andExpect(header().doesNotExist(SitzungRestzeitFilter.REST));
	}

	@Test
	void verlaengernErneuertSofort() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(600));
		when(tokenClient.erneuern("rt")).thenReturn(
				new KeycloakTokens("rt-neu", Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT)));

		MvcResult ergebnis = mockMvc.perform(post("/api/sitzung/verlaengern").with(csrf()).session(session))
				.andExpect(status().isNoContent())
				.andReturn();

		// Obwohl das Access Token noch gilt.
		verify(tokenClient).erneuern("rt");
		assertThat(rest(ergebnis)).isCloseTo(SESSION_TIMEOUT, within(2L));
		// Das feste Ende verschiebt sich nicht.
		assertThat(maxRest(ergebnis)).isCloseTo(SITZUNG_MAX, within(2L));
		assertThat(session.getAttribute(KeycloakSitzung.ATTRIBUT))
				.isInstanceOfSatisfying(KeycloakSitzung.class, s -> assertThat(s.refreshToken()).isEqualTo("rt-neu"));
	}

	@Test
	void verlaengernOhneAnmeldung() throws Exception {
		mockMvc.perform(post("/api/sitzung/verlaengern").with(csrf()))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("NICHT_ANGEMELDET"));
	}

	@Test
	void verlaengernOhneCsrfTokenAbgelehnt() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));

		mockMvc.perform(post("/api/sitzung/verlaengern").session(session))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("CSRF_TOKEN_UNGUELTIG"));
	}

	@Test
	void verlaengernBeendeterKeycloakSitzungMeldetAb() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));
		when(tokenClient.erneuern("rt"))
				.thenThrow(new AnmeldungFehlgeschlagenException(Grund.UNGUELTIG, "Session not active"));

		mockMvc.perform(post("/api/sitzung/verlaengern").with(csrf()).session(session))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("NICHT_ANGEMELDET"))
				.andExpect(header().doesNotExist(SitzungRestzeitFilter.REST));

		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void verlaengernOhneKeycloakMeldetNichtAb() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));
		when(tokenClient.erneuern("rt"))
				.thenThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")));

		mockMvc.perform(post("/api/sitzung/verlaengern").with(csrf()).session(session))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("KEYCLOAK_NICHT_ERREICHBAR"))
				.andExpect(header().exists(SitzungRestzeitFilter.REST));

		assertThat(session.isInvalid()).isFalse();
	}

	/** Ohne bekanntes Ende keine Anmeldung, und die Sitzung bei Keycloak bleibt nicht offen. */
	@Test
	void anmeldungScheitertOhneSitzungsdauer() throws Exception {
		UUID nutzerId = TestNutzer.anlegen(jdbc);
		haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));
		when(tokenClient.anmelden("max@example.org", "Geheim123!")).thenReturn(new KeycloakTokenClient.Anmeldedaten(
				idToken(nutzerId), new KeycloakTokens("rt", Instant.now().plusSeconds(300), null)));
		when(keycloakRealm.sitzungHoechstdauer())
				.thenThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")));

		mockMvc.perform(post("/api/anmeldung").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(ANFRAGE))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("KEYCLOAK_NICHT_ERREICHBAR"));

		verify(tokenClient).abmelden("rt");
	}

	/**
	 * Die SPA fragt den Systemstatus alle 30 s ab und schickt das Session-Cookie mit. Weder die Security-Kette noch
	 * Spring MVC dürfen die Session dabei holen, sonst verlängert Tomcat sie; erneuert wird auch nichts.
	 */
	@Test
	void systemstatusFasstSessionNichtAn() throws Exception {
		MockHttpSession session = anmelden(Instant.now().minusSeconds(1), Instant.now().plusSeconds(SESSION_TIMEOUT));
		List<String> zugriffe = new ArrayList<>();

		mockMvc.perform(get("/actuator/health/systemstatus").session(session).with(sessionZugriffe(zugriffe)))
				.andExpect(status().isOk())
				.andExpect(header().doesNotExist(SitzungRestzeitFilter.REST));

		assertThat(zugriffe).isEmpty();
		verify(tokenClient, never()).erneuern(anyString());
	}

	@Test
	void infoFasstSessionNichtAn() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));
		List<String> zugriffe = new ArrayList<>();

		mockMvc.perform(get("/actuator/info").session(session).with(sessionZugriffe(zugriffe)))
				.andExpect(status().isOk());

		assertThat(zugriffe).isEmpty();
	}

	/** Gegenprobe: Unter /api holt die Anwendung die Session, sonst wäre die Prüfung oben wertlos. */
	@Test
	void apiFasstSessionAn() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));
		List<String> zugriffe = new ArrayList<>();

		mockMvc.perform(get("/api/haushalt").session(session).with(sessionZugriffe(zugriffe)))
				.andExpect(status().isOk());

		assertThat(zugriffe).isNotEmpty();
	}

	/** Nur Health und Info sind freigegeben, auch für Angemeldete: Die Kette unter /actuator kennt keine Anmeldung. */
	@Test
	void andereActuatorEndpunkteGesperrt() throws Exception {
		MockHttpSession session = anmelden(Instant.now().plusSeconds(300), Instant.now().plusSeconds(SESSION_TIMEOUT));

		mockMvc.perform(get("/actuator/env").session(session))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("NICHT_ANGEMELDET"));
	}

	private MockHttpSession anmelden(Instant accessTokenAblauf, Instant refreshTokenAblauf) throws Exception {
		return (MockHttpSession) anmeldenMitErgebnis(accessTokenAblauf, refreshTokenAblauf).getRequest()
				.getSession(false);
	}

	/** Meldet einen Nutzer mit Haushalt an, sonst gäbe {@code /api/haushalt} 404. */
	private MvcResult anmeldenMitErgebnis(Instant accessTokenAblauf, Instant refreshTokenAblauf) throws Exception {
		UUID nutzerId = TestNutzer.anlegen(jdbc);
		haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));
		when(tokenClient.anmelden("max@example.org", "Geheim123!")).thenReturn(new KeycloakTokenClient.Anmeldedaten(
				idToken(nutzerId), new KeycloakTokens("rt", accessTokenAblauf, refreshTokenAblauf)));

		return mockMvc.perform(post("/api/anmeldung").with(csrf())
						.contentType(MediaType.APPLICATION_JSON).content(ANFRAGE))
				.andExpect(status().isNoContent())
				.andReturn();
	}

	/**
	 * Merkt sich, welche Klasse die Session des Requests holt; ausgenommen MockMvc selbst, das den Request nach dem
	 * Test protokolliert ({@link PrintingResultHandler}). Für Tomcat zählt jedes {@code getSession}, auch mit
	 * {@code false}, als Zugriff und verlängert die Session.
	 */
	private static RequestPostProcessor sessionZugriffe(List<String> zugriffe) {
		return request -> {
			MockHttpServletRequest spion = spy(request);
			Answer<Object> merken = aufruf -> {
				String aufrufer = StackWalker.getInstance().walk(frames -> frames
						.map(StackWalker.StackFrame::getClassName)
						.filter(klasse -> !klasse.startsWith("org.mockito") && !klasse.startsWith("net.bytebuddy")
								&& !klasse.equals(MockHttpServletRequest.class.getName())
								&& !klasse.equals(HttpServletRequestWrapper.class.getName())
								&& !klasse.startsWith(SitzungControllerTests.class.getName()))
						.findFirst()
						.orElse("?"));
				if (!aufrufer.equals(PrintingResultHandler.class.getName())) {
					zugriffe.add(aufrufer);
				}
				return aufruf.callRealMethod();
			};
			doAnswer(merken).when(spion).getSession(anyBoolean());
			doAnswer(merken).when(spion).getSession();
			return spion;
		};
	}

	private static long rest(MvcResult ergebnis) {
		return Long.parseLong(ergebnis.getResponse().getHeader(SitzungRestzeitFilter.REST));
	}

	private static long maxRest(MvcResult ergebnis) {
		return Long.parseLong(ergebnis.getResponse().getHeader(SitzungRestzeitFilter.MAX_REST));
	}

	private static OidcIdToken idToken(UUID kontoId) {
		return OidcIdToken.withTokenValue("id-token")
				.subject(kontoId.toString())
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

}
