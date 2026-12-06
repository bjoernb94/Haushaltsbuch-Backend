package de.bochmann.haushaltsbuch.nutzer;

import de.bochmann.haushaltsbuch.shared.security.KeycloakAdminClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

import java.time.Clock;

/**
 * Zugriff auf die Keycloak Admin REST API über {@link KeycloakAdminClient} (Service Account, Rollen und Client-Scope
 * siehe dort).
 */
@Configuration(proxyBeanMethods = false)
class KeycloakAdminConfig {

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

}
