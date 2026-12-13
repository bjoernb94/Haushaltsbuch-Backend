package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakRealmTests {

	private static final String ADMIN_URI = "http://keycloak.test/admin/realms/haushaltsbuch";

	private static final Instant JETZT = Instant.parse("2026-12-06T10:00:00Z");

	private final Clock clock = mock(Clock.class);

	private MockRestServiceServer server;

	private KeycloakRealm realm;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl(ADMIN_URI);
		server = MockRestServiceServer.bindTo(builder).build();
		realm = new KeycloakRealm(builder.build(), clock);
		when(clock.instant()).thenReturn(JETZT);
	}

	@Test
	void liestSitzungHoechstdauerUndMerktSieSich() {
		server.expect(once(), requestTo(ADMIN_URI)).andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("{\"ssoSessionMaxLifespan\": 36000}", MediaType.APPLICATION_JSON));

		assertThat(realm.sitzungHoechstdauer()).isEqualTo(Duration.ofHours(10));
		when(clock.instant()).thenReturn(JETZT.plus(KeycloakRealm.GUELTIGKEIT).minusSeconds(1));
		assertThat(realm.sitzungHoechstdauer()).isEqualTo(Duration.ofHours(10));
		server.verify();
	}

	@Test
	void liestNachAblaufNeu() {
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"ssoSessionMaxLifespan\": 36000}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"ssoSessionMaxLifespan\": 7200}", MediaType.APPLICATION_JSON));

		realm.sitzungHoechstdauer();
		when(clock.instant()).thenReturn(JETZT.plus(KeycloakRealm.GUELTIGKEIT));
		assertThat(realm.sitzungHoechstdauer()).isEqualTo(Duration.ofHours(2));
		server.verify();
	}

	/** Ohne Rolle view-realm liefert Keycloak eine gekürzte Darstellung des Realms. */
	@Test
	void fehlenderWertIstFehler() {
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"realm\": \"haushaltsbuch\"}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(realm::sitzungHoechstdauer)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("view-realm");
	}

}
