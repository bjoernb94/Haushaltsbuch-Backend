package de.bochmann.haushaltsbuch.shared.security;

import de.bochmann.haushaltsbuch.shared.Komponente;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Security-Konfiguration. Angemeldet wird nur per Session: Die SPA schickt E-Mail und Passwort an
 * {@code POST /api/anmeldung}, das Backend holt die Tokens direkt bei Keycloak ({@link Anmeldung}),
 * das Frontend erhält nur ein Session-Cookie. Es gibt keine Weiterleitung zu Keycloak und bewusst
 * keine Anmeldung per Bearer-Token (kein Resource Server, siehe ADR 0009).
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

	private static final String[] OPENAPI_PATHS = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, KomponentenAbfrage komponentenAbfrage,
			KeycloakTokenClient tokenClient, CsrfTokenRepository csrfTokenRepository,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver fehlerBehandlung,
			@Value("${haushaltsbuch.security.openapi-public:false}") boolean openApiPublic) throws Exception {
		http.authorizeHttpRequests(auth -> {
			auth.requestMatchers("/actuator/health/**", "/actuator/info").permitAll();
			if (openApiPublic) {
				auth.requestMatchers(OPENAPI_PATHS).permitAll();
			}
			// Eigenes Registrierungsformular der SPA; legt das Konto über die Keycloak Admin API an.
			auth.requestMatchers(HttpMethod.POST, "/api/registrierung", "/api/anmeldung").permitAll();
			// Passwortrichtlinie für das Registrierungsformular (ADR 0026).
			auth.requestMatchers(HttpMethod.GET, "/api/nutzer/passwortrichtlinie").permitAll();
			// Fachbereiche nur mit gebuchter Komponente, sonst 403.
			auth.requestMatchers("/api/buchungen/**").access(gebucht(Komponente.FINANZUEBERSICHT, komponentenAbfrage));
			auth.requestMatchers("/api/vertraege/**").access(gebucht(Komponente.VERTRAGSUEBERSICHT, komponentenAbfrage));
			auth.requestMatchers("/api/versorgung/**").access(gebucht(Komponente.VERSORGUNGSVERTRAEGE, komponentenAbfrage));
			auth.requestMatchers("/api/portfolio/**").access(gebucht(Komponente.PORTFOLIO, komponentenAbfrage));
			auth.requestMatchers("/api/**").authenticated();
			auth.anyRequest().authenticated();
		});

		// Prüft bei Session-Anmeldungen regelmäßig, ob die Sitzung bei Keycloak noch besteht.
		http.addFilterBefore(new SitzungErneuernFilter(tokenClient), SecurityContextHolderFilter.class);

		// POST /api/abmeldung beendet die Session im Backend und die Sitzung bei Keycloak.
		http.logout(logout -> logout
				.logoutUrl("/api/abmeldung")
				.addLogoutHandler(new KeycloakLogoutHandler(tokenClient))
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));

		// Keycloak-Rollen werden bewusst nicht ausgewertet; der Zugriff auf Fachbereiche hängt an den
		// gebuchten Komponenten. Werden später Rollen gebraucht (z. B. Admin-Bereich): Keycloak liefert
		// sie im Access Token unter "realm_access.roles" bzw. "resource_access.<client-id>.roles".
		// Dann in Anmeldung die Authorities des DefaultOidcUser daraus befüllen (und bei der
		// Erneuerung der Sitzung aktualisieren).

		// Ohne Anmeldung 401, ohne Berechtigung oder CSRF-Token 403; eine Login-Seite im Backend gibt es
		// nicht. Die Antwort schreibt die zentrale Fehlerbehandlung (shared.fehler) als ProblemDetail.
		http.exceptionHandling(ex -> ex
				.authenticationEntryPoint((request, response, e) -> fehlerBehandlung.resolveException(request, response, null, e))
				.accessDeniedHandler((request, response, e) -> fehlerBehandlung.resolveException(request, response, null, e)));

		// Session-Cookie im BFF-Muster erfordert CSRF-Schutz; das Token wird als Cookie
		// (XSRF-TOKEN) an die SPA ausgeliefert und als Header X-XSRF-TOKEN zurückerwartet.
		// Eigenes Repository, damit die Anmeldung das Token erneuern kann.
		http.csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository));

		return http.build();
	}

	/**
	 * Erlaubt den Zugriff nur, wenn der angemeldete Nutzer die Komponente gebucht hat. Die
	 * Komponenten werden bei jeder Anfrage gelesen, damit Änderungen sofort greifen. Anonyme
	 * Anfragen werden abgelehnt und erhalten über den Entry Point 401.
	 */
	private static AuthorizationManager<RequestAuthorizationContext> gebucht(Komponente komponente,
			KomponentenAbfrage komponentenAbfrage) {
		return (authentication, kontext) -> new AuthorizationDecision(AngemeldeterNutzer.id(authentication.get())
				.map(id -> komponentenAbfrage.komponentenVon(id).contains(komponente))
				.orElse(false));
	}

}
