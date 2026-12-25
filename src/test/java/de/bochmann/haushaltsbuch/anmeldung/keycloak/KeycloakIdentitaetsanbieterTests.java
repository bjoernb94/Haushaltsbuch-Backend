package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.EmailBereitsVergebenException;
import de.bochmann.haushaltsbuch.anmeldung.Kontoangaben;
import de.bochmann.haushaltsbuch.anmeldung.PasswortAbgelehntException;
import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;
import de.bochmann.haushaltsbuch.anmeldung.RegistrierungAbgelehntException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withCreatedEntity;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakIdentitaetsanbieterTests {

	private static final String ADMIN_URI = "http://keycloak.test/admin/realms/haushaltsbuch";

	private static final Instant JETZT = Instant.parse("2026-12-04T10:00:00Z");

	private final Clock clock = mock(Clock.class);

	private MockRestServiceServer server;

	private KeycloakIdentitaetsanbieter identitaetsanbieter;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl(ADMIN_URI);
		server = MockRestServiceServer.bindTo(builder).build();
		identitaetsanbieter = new KeycloakIdentitaetsanbieter(builder.build(), clock);
		when(clock.instant()).thenReturn(JETZT);
	}

	@Test
	void legtKontoAnUndLiefertIdAusLocation() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(jsonPath("$.username").value("max@example.org"))
				.andExpect(jsonPath("$.email").value("max@example.org"))
				.andExpect(jsonPath("$.firstName").value("Max"))
				.andExpect(jsonPath("$.lastName").value("Muster"))
				.andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.credentials[0].type").value("password"))
				.andExpect(jsonPath("$.credentials[0].value").value("geheim123"))
				.andExpect(jsonPath("$.credentials[0].temporary").value(false))
				.andRespond(withCreatedEntity(URI.create(ADMIN_URI + "/users/" + id)));

		assertThat(identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim123", "Max", "Muster"))
				.isEqualTo(id);
		server.verify();
	}

	@Test
	void vorhandenesKontoAlsKonflikt() {
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andRespond(withStatus(CONFLICT).contentType(MediaType.APPLICATION_JSON)
						.body("{\"errorMessage\": \"User exists with same username\"}"));

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim123", "Max", "Muster"))
				.isInstanceOf(EmailBereitsVergebenException.class);
	}

	/** Code und Parameter der Regel kommen aus der Richtlinie des Realms, die Meldung von Keycloak. */
	@Test
	void passwortRichtlinieAlsVerletzteRegel() {
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalidPasswordMinLengthMessage\","
								+ " \"error_description\": \"Invalid password: minimum length 12.\"}"));
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"passwordPolicy\": \"digits(2) and length(12)\"}",
						MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "kurz", "Max", "Muster"))
				.isInstanceOfSatisfying(PasswortAbgelehntException.class, e -> assertThat(e.regel())
						.isEqualTo(new Passwortregel("Size", Map.of("min", 12))))
				.hasMessage("Invalid password: minimum length 12.");
		server.verify();
	}

	/** Die zwischengespeicherte Richtlinie reicht, Keycloak wird nicht erneut gefragt. */
	@Test
	void verletzteRegelAusZwischengespeicherterRichtlinie() {
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"passwordPolicy\": \"digits(2)\"}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalidPasswordMinDigitsMessage\"}"));
		identitaetsanbieter.passwortregeln();

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim", "Max", "Muster"))
				.isInstanceOfSatisfying(PasswortAbgelehntException.class, e -> assertThat(e.regel())
						.isEqualTo(new Passwortregel("Ziffern", Map.of("min", 2))));
		server.verify();
	}

	/** Z.&nbsp;B. weil die Richtlinie im Realm gerade geändert wurde: dann wie bisher allgemein abgelehnt. */
	@Test
	void verletzteRegelNichtInDerRichtlinie() {
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalidPasswordMinDigitsMessage\","
								+ " \"error_description\": \"Invalid password: must contain at least 1 numerical digits.\"}"));
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"passwordPolicy\": \"length(8)\"}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim", "Max", "Muster"))
				.isInstanceOf(RegistrierungAbgelehntException.class)
				.hasMessage("Invalid password: must contain at least 1 numerical digits.");
		server.verify();
	}

	/** Andere Ablehnungen haben nichts mit der Richtlinie zu tun; sie wird dafür nicht gelesen. */
	@Test
	void andereAblehnungOhneRichtlinie() {
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
						.body("{\"errorMessage\": \"error-invalid-email\"}"));

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "Geheim123!", "Max", "Muster"))
				.isInstanceOf(RegistrierungAbgelehntException.class)
				.hasMessage("error-invalid-email");
		server.verify();
	}

	/** Z.&nbsp;B. fehlende Rolle oder fehlender Scope (#113): ein Konfigurationsfehler, kein Fehler des Nutzers. */
	@Test
	void andererStatusIstFehler() {
		server.expect(requestTo(ADMIN_URI + "/users")).andRespond(withStatus(FORBIDDEN));

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim123", "Max", "Muster"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("403");
	}

	@Test
	void ohneLocationIstFehler() {
		server.expect(requestTo(ADMIN_URI + "/users")).andRespond(withSuccess());

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "geheim123", "Max", "Muster"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Location");
	}

	/** Ohne Text vom Identity Provider eine allgemeine Meldung; ein leerer Text zählt wie keiner. */
	@Test
	void ablehnungOhneText() {
		server.expect(requestTo(ADMIN_URI + "/users")).andRespond(withBadRequest());
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON).body("{\"errorMessage\": \" \"}"));

		for (int i = 0; i < 2; i++) {
			assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "kurz", "Max", "Muster"))
					.isInstanceOf(RegistrierungAbgelehntException.class)
					.hasMessage("Registration was rejected by Keycloak.");
		}
	}

	@Test
	void loeschtKonto() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id))
				.andExpect(method(HttpMethod.DELETE))
				.andRespond(withNoContent());

		identitaetsanbieter.benutzerLoeschen(id);
		server.verify();
	}

	/** Schon gelöscht, z.&nbsp;B. von einem vorherigen Aufruf trotz Timeout. */
	@Test
	void unbekanntesKontoGiltAlsGeloescht() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id))
				.andExpect(method(HttpMethod.DELETE))
				.andRespond(withStatus(NOT_FOUND));

		identitaetsanbieter.benutzerLoeschen(id);
		server.verify();
	}

	@Test
	void andererFehlerBeimLoeschen() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id)).andRespond(withStatus(FORBIDDEN));

		assertThatThrownBy(() -> identitaetsanbieter.benutzerLoeschen(id))
				.isInstanceOf(HttpClientErrorException.Forbidden.class);
	}

	@Test
	void liestKonto() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("""
						{"email": "max@example.org", "firstName": "Max", "lastName": "Muster", "enabled": true}
						""", MediaType.APPLICATION_JSON));

		assertThat(identitaetsanbieter.kontoLesen(id)).isEqualTo(new Kontoangaben("max@example.org", "Max", "Muster"));
		server.verify();
	}

	@Test
	void unbekanntesKontoLaesstSichNichtLesen() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id)).andRespond(withStatus(NOT_FOUND));

		assertThatThrownBy(() -> identitaetsanbieter.kontoLesen(id))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(id.toString());
	}

	/** Die Meldung landet im Log und nennt deshalb nur das Feld. */
	@Test
	void kontoOhneEmailIstEinFehler() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id))
				.andRespond(withSuccess("{\"firstName\": \"Max\", \"lastName\": \"Muster\"}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> identitaetsanbieter.kontoLesen(id))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("email")
				.hasMessageNotContaining("Muster");
	}

	@Test
	void liestVornamen() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("{\"firstName\": \"Erika\", \"lastName\": \"Muster\"}",
						MediaType.APPLICATION_JSON));

		assertThat(identitaetsanbieter.vornameLesen(id)).contains("Erika");
		server.verify();
	}

	/** Ein gelöschtes Konto oder eines ohne Vornamen ist kein Fehler: Die Anzeige kommt ohne Namen aus. */
	@ParameterizedTest
	@ValueSource(strings = {"{\"lastName\": \"Muster\"}", "{\"firstName\": \" \"}"})
	void kontoOhneVornamen(String konto) {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id)).andRespond(withSuccess(konto, MediaType.APPLICATION_JSON));

		assertThat(identitaetsanbieter.vornameLesen(id)).isEmpty();
	}

	@Test
	void unbekanntesKontoOhneVornamen() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id)).andRespond(withStatus(NOT_FOUND));

		assertThat(identitaetsanbieter.vornameLesen(id)).isEmpty();
	}

	@Test
	void andererFehlerBeimLesenDesVornamens() {
		UUID id = UUID.randomUUID();
		server.expect(requestTo(ADMIN_URI + "/users/" + id)).andRespond(withStatus(FORBIDDEN));

		assertThatThrownBy(() -> identitaetsanbieter.vornameLesen(id)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void liestPasswortrichtlinieDesRealms() {
		server.expect(requestTo(ADMIN_URI))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("{\"realm\": \"haushaltsbuch\", \"passwordPolicy\": \"length(12) and digits(2)\"}",
						MediaType.APPLICATION_JSON));

		assertThat(identitaetsanbieter.passwortregeln()).containsExactly(
				new Passwortregel("Size", Map.of("min", 12)),
				new Passwortregel("Ziffern", Map.of("min", 2)));
		server.verify();
	}

	/**
	 * Ohne {@code passwordPolicy}: Realm ohne Richtlinie oder Service Account ohne {@code view-realm} (Keycloak 26
	 * liefert dann eine gekürzte Darstellung des Realms statt 403). Beides ist ein Fehler der Umgebung (#212).
	 */
	@ParameterizedTest
	@ValueSource(strings = {
			"{\"realm\": \"haushaltsbuch\"}",
			"{\"realm\": \"haushaltsbuch\", \"passwordPolicy\": \"\"}",
			"{\"realm\": \"haushaltsbuch\", \"passwordPolicy\": \"hashIterations(210000)\"}"})
	void ohneRegelnIstFehler(String realm) {
		server.expect(requestTo(ADMIN_URI)).andRespond(withSuccess(realm, MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> identitaetsanbieter.passwortregeln())
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("view-realm");
	}

	/** Eine fehlende Richtlinie wird nicht zwischengespeichert: Die Korrektur im Realm wirkt sofort. */
	@Test
	void fehlendeRichtlinieNichtZwischengespeichert() {
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"realm\": \"haushaltsbuch\"}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"passwordPolicy\": \"length(8)\"}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> identitaetsanbieter.passwortregeln()).isInstanceOf(IllegalStateException.class);
		assertThat(identitaetsanbieter.passwortregeln()).containsExactly(new Passwortregel("Size", Map.of("min", 8)));
		server.verify();
	}

	/** Lehnt Keycloak ein Passwort ab und fehlt die Richtlinie, ist das ebenfalls ein Fehler der Umgebung. */
	@Test
	void abgelehntesPasswortOhneRichtlinieIstFehler() {
		server.expect(requestTo(ADMIN_URI + "/users"))
				.andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\": \"invalidPasswordMinLengthMessage\"}"));
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"realm\": \"haushaltsbuch\"}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> identitaetsanbieter.benutzerAnlegen("max@example.org", "kurz", "Max", "Muster"))
				.isInstanceOf(IllegalStateException.class);
		server.verify();
	}

	/** Gelesen wird höchstens einmal je {@link KeycloakIdentitaetsanbieter#GUELTIGKEIT_RICHTLINIE}. */
	@Test
	void passwortrichtlinieZwischengespeichert() {
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"passwordPolicy\": \"length(8)\"}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(ADMIN_URI))
				.andRespond(withSuccess("{\"passwordPolicy\": \"length(10)\"}", MediaType.APPLICATION_JSON));

		assertThat(identitaetsanbieter.passwortregeln()).containsExactly(new Passwortregel("Size", Map.of("min", 8)));

		when(clock.instant()).thenReturn(JETZT.plus(KeycloakIdentitaetsanbieter.GUELTIGKEIT_RICHTLINIE).minusSeconds(1));
		assertThat(identitaetsanbieter.passwortregeln()).containsExactly(new Passwortregel("Size", Map.of("min", 8)));

		when(clock.instant()).thenReturn(JETZT.plus(KeycloakIdentitaetsanbieter.GUELTIGKEIT_RICHTLINIE));
		assertThat(identitaetsanbieter.passwortregeln()).containsExactly(new Passwortregel("Size", Map.of("min", 10)));
		server.verify();
	}

	/** Ohne Rolle {@code view-realm}: ein Konfigurationsfehler, keine abgelaufene Richtlinie als Ersatz. */
	@Test
	void passwortrichtlinieOhneRechtIstFehler() {
		server.expect(requestTo(ADMIN_URI)).andRespond(withStatus(FORBIDDEN));

		assertThatThrownBy(() -> identitaetsanbieter.passwortregeln())
				.isInstanceOf(HttpClientErrorException.Forbidden.class);
	}

}
