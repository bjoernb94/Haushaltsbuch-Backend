package de.bochmann.haushaltsbuch.shared.security;

import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltAbfrage;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.Resource;
import com.nimbusds.jose.util.ResourceRetriever;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.List;

/**
 * Anmeldung mit E-Mail und Passwort über das Backend (siehe {@link Anmeldung}).
 */
@Configuration(proxyBeanMethods = false)
class AnmeldungConfig {

	/** Wird auch in der Filterkette verwendet, damit die Anmeldung das CSRF-Token erneuern kann. */
	@Bean
	CsrfTokenRepository csrfTokenRepository() {
		return CookieCsrfTokenRepository.withHttpOnlyFalse();
	}

	/**
	 * @param requestFactory von Boot, mit den Timeouts aus {@code spring.http.clients.*}; gilt auch für
	 *        das Laden der Schlüssel des Realms
	 */
	@Bean
	KeycloakTokenClient keycloakTokenClient(@Value("${haushaltsbuch.keycloak.issuer-uri}") String issuerUri,
			@Value("${haushaltsbuch.keycloak.client-id}") String clientId,
			@Value("${haushaltsbuch.keycloak.client-secret}") String clientSecret,
			ClientHttpRequestFactory requestFactory) {
		RestClient restClient = RestClient.builder()
				.requestFactory(requestFactory)
				.baseUrl(issuerUri + "/protocol/openid-connect")
				.build();
		// Prüft das ID-Token: Signatur mit den Schlüsseln des Realms (beim ersten Gebrauch geladen,
		// der Start braucht Keycloak nicht), Ablauf, Issuer und Audience (unser Client).
		var idTokenDecoder = NimbusJwtDecoder.withJwkSource(schluessel(issuerUri, requestFactory)).build();
		idTokenDecoder.setJwtValidator(JwtValidators.createDefaultWithValidators(
				new JwtIssuerValidator(issuerUri), new JwtAudienceValidator(clientId)));
		return new KeycloakTokenClient(restClient, idTokenDecoder, clientId, clientSecret);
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

	@Bean
	Sitzungserneuerung sitzungserneuerung(KeycloakTokenClient tokenClient) {
		return new Sitzungserneuerung(tokenClient);
	}

	@Bean
	Anmeldung anmeldung(KeycloakTokenClient tokenClient, KeycloakRealm keycloakRealm, HaushaltAbfrage haushaltAbfrage,
			CsrfTokenRepository csrfTokenRepository) {
		return new Anmeldung(tokenClient, keycloakRealm, haushaltAbfrage, new CompositeSessionAuthenticationStrategy(List.of(
				new ChangeSessionIdAuthenticationStrategy(),
				new CsrfAuthenticationStrategy(csrfTokenRepository))), csrfTokenRepository);
	}

}
