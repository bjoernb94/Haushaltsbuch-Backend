package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.Resource;
import com.nimbusds.jose.util.ResourceRetriever;
import de.bochmann.haushaltsbuch.anmeldung.Anmeldung;
import de.bochmann.haushaltsbuch.anmeldung.NutzerAbfrage;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakRealm;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokenClient;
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
 * Anmeldung mit E-Mail und Passwort über das Backend (siehe {@link Anmeldung}); die Zugriffe auf Keycloak
 * kommen aus {@code anmeldung.keycloak}.
 */
@Configuration(proxyBeanMethods = false)
class AnmeldungConfig {

	/**
	 * Wird auch in der Filterkette verwendet, damit die Anmeldung das CSRF-Token erneuern kann. {@code Secure} wie am
	 * Session-Cookie: in {@code prod} immer, sonst nur bei HTTPS (auch hinter dem Reverse Proxy, siehe
	 * {@code server.forward-headers-strategy}).
	 */
	@Bean
	CsrfTokenRepository csrfTokenRepository(@Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
		CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		if (secure) {
			repository.setCookieCustomizer(cookie -> cookie.secure(true));
		}
		return repository;
	}

	@Bean
	Sitzungserneuerung sitzungserneuerung(KeycloakTokenClient tokenClient, Clock clock) {
		return new Sitzungserneuerung(tokenClient, clock);
	}

	@Bean
	Anmeldung anmeldung(KeycloakTokenClient tokenClient, KeycloakRealm keycloakRealm, NutzerAbfrage nutzerAbfrage,
			CsrfTokenRepository csrfTokenRepository, Clock clock) {
		return new Sitzungsanmeldung(tokenClient, keycloakRealm, nutzerAbfrage, new CompositeSessionAuthenticationStrategy(List.of(
				new ChangeSessionIdAuthenticationStrategy(),
				new CsrfAuthenticationStrategy(csrfTokenRepository))), csrfTokenRepository, clock);
	}

}
