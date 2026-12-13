package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.Resource;
import com.nimbusds.jose.util.ResourceRetriever;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Duration;

/**
 * Alle Zugriffe auf Keycloak: Token-Endpunkt ({@link KeycloakTokenClient}), Admin REST API über
 * {@link KeycloakAdminClient} (Service Account, Rollen und Client-Scope siehe dort) und der Health-Indikator
 * {@code keycloak} für die Health-Gruppe {@code systemstatus} (siehe {@code application.yml}).
 */
@Configuration(proxyBeanMethods = false)
class KeycloakConfig {

	/** Eigener, kurzer Timeout des Health-Indikators, unabhängig von {@code spring.http.clients.*}. */
	private static final Duration HEALTH_TIMEOUT = Duration.ofSeconds(2);

	/**
	 * @param requestFactory von Boot, mit den Timeouts aus {@code spring.http.clients.*}; gilt auch für
	 *        das Laden der Schlüssel des Realms
	 */
	@Bean
	KeycloakTokenClient keycloakTokenClient(@Value("${haushaltsbuch.keycloak.issuer-uri}") String issuerUri,
			@Value("${haushaltsbuch.keycloak.client-id}") String clientId,
			@Value("${haushaltsbuch.keycloak.client-secret}") String clientSecret,
			ClientHttpRequestFactory requestFactory, Clock clock) {
		RestClient restClient = RestClient.builder()
				.requestFactory(requestFactory)
				.baseUrl(issuerUri + "/protocol/openid-connect")
				.build();
		// Prüft das ID-Token: Signatur mit den Schlüsseln des Realms (beim ersten Gebrauch geladen,
		// der Start braucht Keycloak nicht), Ablauf, Issuer und Audience (unser Client).
		var idTokenDecoder = NimbusJwtDecoder.withJwkSource(schluessel(issuerUri, requestFactory)).build();
		idTokenDecoder.setJwtValidator(JwtValidators.createDefaultWithValidators(
				new JwtIssuerValidator(issuerUri), new JwtAudienceValidator(clientId)));
		return new KeycloakTokenClient(restClient, idTokenDecoder, clientId, clientSecret, clock);
	}

	/**
	 * Schlüssel des Realms ({@code .../certs}), geladen über einen {@link RestClient} mit unserer Request-Factory.
	 * {@code NimbusJwtDecoder.withJwkSetUri} lädt sie nur über ein {@code RestTemplate}, das seit Spring 7.1 veraltet
	 * ist. Zwischenspeichern und Neuladen bei unbekannter Schlüssel-ID wie in den Standardwerten von Nimbus
	 * ({@link JWKSourceBuilder}, fünf Minuten).
	 */
	static JWKSource<SecurityContext> schluessel(String issuerUri, ClientHttpRequestFactory requestFactory) {
		RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();
		ResourceRetriever abruf = url -> {
			try {
				ResponseEntity<String> antwort = restClient.get().uri(url.toURI()).retrieve().toEntity(String.class);
				MediaType typ = antwort.getHeaders().getContentType();
				if (antwort.getBody() == null) {
					throw new IOException("Empty JWK set from " + url);
				}
				return new Resource(antwort.getBody(), typ == null ? null : typ.toString());
			}
			catch (URISyntaxException | RestClientException e) {
				throw new IOException("JWK set could not be loaded from " + url, e);
			}
		};
		try {
			return JWKSourceBuilder.create(
							URI.create(issuerUri + "/protocol/openid-connect/certs").toURL(), abruf)
					.build();
		}
		catch (MalformedURLException e) {
			throw new IllegalArgumentException("Invalid issuer URI: " + issuerUri, e);
		}
	}

	/**
	 * @param requestFactory von Boot, mit den Timeouts aus {@code spring.http.clients.*}
	 * @param clock Uhr der Anwendung, für den Cache
	 */
	@Bean
	KeycloakRealm keycloakRealm(ClientRegistrationRepository clientRegistrations,
			OAuth2AuthorizedClientService authorizedClients,
			@Value("${haushaltsbuch.keycloak.admin-uri}") String adminUri, ClientHttpRequestFactory requestFactory,
			Clock clock) {
		return new KeycloakRealm(
				KeycloakAdminClient.erstellen(clientRegistrations, authorizedClients, adminUri, requestFactory), clock);
	}

	/**
	 * @param requestFactory von Boot, mit den Timeouts aus {@code spring.http.clients.*}; gilt auch für
	 *        das Token des Service Accounts
	 * @param clock Uhr der Anwendung, für den Cache der Passwortrichtlinie
	 */
	@Bean
	Identitaetsanbieter keycloakIdentitaetsanbieter(ClientRegistrationRepository clientRegistrations,
			OAuth2AuthorizedClientService authorizedClients,
			@Value("${haushaltsbuch.keycloak.admin-uri}") String adminUri, ClientHttpRequestFactory requestFactory, Clock clock) {
		return new KeycloakIdentitaetsanbieter(
				KeycloakAdminClient.erstellen(clientRegistrations, authorizedClients, adminUri, requestFactory), clock);
	}

	@Bean
	HealthIndicator keycloakHealthIndicator(@Value("${haushaltsbuch.keycloak.issuer-uri}") String issuerUri, Clock clock) {
		var requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(HEALTH_TIMEOUT);
		requestFactory.setReadTimeout(HEALTH_TIMEOUT);
		RestClient restClient = RestClient.builder()
				.baseUrl(issuerUri)
				.requestFactory(requestFactory)
				.build();
		return new KeycloakHealthIndicator(restClient, clock);
	}

}
