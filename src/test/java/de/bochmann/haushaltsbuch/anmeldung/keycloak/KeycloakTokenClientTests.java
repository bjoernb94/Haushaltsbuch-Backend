package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException;
import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException.Grund;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakTokenClientTests {

	private static final String OIDC_URI = "http://keycloak.test/realms/haushaltsbuch/protocol/openid-connect";

	private MockRestServiceServer server;

	private static final Instant JETZT = Instant.parse("2026-03-01T10:00:00Z");

	private final Clock clock = Clock.fixed(JETZT, ZoneId.of("Europe/Berlin"));

	private final JwtDecoder jwtDecoder = mock(JwtDecoder.class);

	private KeycloakTokenClient tokenClient;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl(OIDC_URI);
		server = MockRestServiceServer.bindTo(builder).build();
		tokenClient = new KeycloakTokenClient(builder.build(), jwtDecoder, "haushaltsbuch-backend", "geheim", clock);
	}

	@Test
	void meldetMitPasswortAn() {
		server.expect(requestTo(OIDC_URI + "/token"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().formDataContains(Map.of(
						"grant_type", "password",
						"client_id", "haushaltsbuch-backend",
						"client_secret", "geheim",
						"username", "max@example.org",
						"password", "Geheim123!",
						"scope", "openid")))
				.andRespond(withSuccess("""
						{"access_token": "at", "expires_in": 300, "refresh_token": "rt", "refresh_expires_in": 1800, "id_token": "it"}
						""", MediaType.APPLICATION_JSON));
		when(jwtDecoder.decode("it")).thenReturn(Jwt.withTokenValue("it").header("alg", "RS256")
				.subject("4f9d3c2e-6a1b-4c8d-9e0f-123456789abc")
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build());

		var anmeldedaten = tokenClient.anmelden("max@example.org", "Geheim123!");

		assertThat(anmeldedaten.idToken().getSubject()).isEqualTo("4f9d3c2e-6a1b-4c8d-9e0f-123456789abc");
		assertThat(anmeldedaten.tokens().refreshToken()).isEqualTo("rt");
		assertThat(anmeldedaten.tokens().accessTokenAblauf()).isEqualTo(JETZT.plusSeconds(300));
		assertThat(anmeldedaten.tokens().refreshTokenAblauf()).isEqualTo(JETZT.plusSeconds(1800));
		server.verify();
	}

	@Test
	void falschesPasswortUngueltig() {
		server.expect(requestTo(OIDC_URI + "/token"))
				.andRespond(withStatus(UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalid_grant\", \"error_description\": \"Invalid user credentials\"}"));

		assertThatThrownBy(() -> tokenClient.anmelden("max@example.org", "falsch"))
				.isInstanceOfSatisfying(AnmeldungFehlgeschlagenException.class,
						e -> assertThat(e.getGrund()).isEqualTo(Grund.UNGUELTIG));
	}

	@Test
	void deaktiviertesKontoGesperrt() {
		server.expect(requestTo(OIDC_URI + "/token"))
				.andRespond(withStatus(BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalid_grant\", \"error_description\": \"Account disabled\"}"));

		assertThatThrownBy(() -> tokenClient.anmelden("max@example.org", "Geheim123!"))
				.isInstanceOfSatisfying(AnmeldungFehlgeschlagenException.class,
						e -> assertThat(e.getGrund()).isEqualTo(Grund.GESPERRT));
	}

	@Test
	void offenePflichtschritteNichtEingerichtet() {
		server.expect(requestTo(OIDC_URI + "/token"))
				.andRespond(withStatus(BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalid_grant\", \"error_description\": \"Account is not fully set up\"}"));

		assertThatThrownBy(() -> tokenClient.anmelden("max@example.org", "Geheim123!"))
				.isInstanceOfSatisfying(AnmeldungFehlgeschlagenException.class,
						e -> assertThat(e.getGrund()).isEqualTo(Grund.NICHT_EINGERICHTET));
	}

	@Test
	void abgeschalteterPasswortGrantIstKonfigurationsfehler() {
		server.expect(requestTo(OIDC_URI + "/token"))
				.andRespond(withStatus(BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"unauthorized_client\","
								+ " \"error_description\": \"Client not allowed for direct access grants\"}"));

		assertThatThrownBy(() -> tokenClient.anmelden("max@example.org", "Geheim123!"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("unauthorized_client");
	}

	/** Ohne Body oder ohne {@code error} lässt sich kein abgelehntes Passwort erkennen: Konfigurationsfehler. */
	@Test
	void fehlerOhneBodyOderErrorIstKonfigurationsfehler() {
		server.expect(requestTo(OIDC_URI + "/token")).andRespond(withStatus(UNAUTHORIZED));
		server.expect(requestTo(OIDC_URI + "/token"))
				.andRespond(withStatus(BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body("{}"));

		for (int i = 0; i < 2; i++) {
			assertThatThrownBy(() -> tokenClient.anmelden("max@example.org", "Geheim123!"))
					.isInstanceOf(IllegalStateException.class)
					.hasMessageContaining("null (null)");
		}
	}

	@Test
	void erfolgOhneBodyIstFehler() {
		server.expect(requestTo(OIDC_URI + "/token")).andRespond(withSuccess());

		assertThatThrownBy(() -> tokenClient.erneuern("rt"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("200");
	}

	@Test
	void erneuertSitzung() {
		server.expect(requestTo(OIDC_URI + "/token"))
				.andExpect(content().formDataContains(Map.of(
						"grant_type", "refresh_token",
						"refresh_token", "rt-alt")))
				.andRespond(withSuccess("""
						{"access_token": "at", "expires_in": 300, "refresh_token": "rt-neu"}
						""", MediaType.APPLICATION_JSON));

		KeycloakTokens tokens = tokenClient.erneuern("rt-alt");
		assertThat(tokens.refreshToken()).isEqualTo("rt-neu");
		// Ohne refresh_expires_in (oder 0, z. B. Offline-Token) gibt es keinen Ablauf.
		assertThat(tokens.refreshTokenAblauf()).isNull();
		server.verify();
	}

	@Test
	void beendeteSitzungNichtErneuerbar() {
		server.expect(requestTo(OIDC_URI + "/token"))
				.andRespond(withStatus(BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalid_grant\", \"error_description\": \"Session not active\"}"));

		assertThatThrownBy(() -> tokenClient.erneuern("rt"))
				.isInstanceOf(AnmeldungFehlgeschlagenException.class);
	}

	@Test
	void meldetBeiKeycloakAb() {
		server.expect(requestTo(OIDC_URI + "/logout"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().formDataContains(Map.of(
						"client_id", "haushaltsbuch-backend",
						"client_secret", "geheim",
						"refresh_token", "rt")))
				.andRespond(withNoContent());

		tokenClient.abmelden("rt");
		server.verify();
	}

}
