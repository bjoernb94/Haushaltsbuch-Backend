package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.anmeldung.KomponentenAbfrage;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokenClient;
import de.bochmann.haushaltsbuch.shared.GemeinsamerBereich;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.security.AngemeldeterNutzer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.FlashMapManager;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

/**
 * Security-Konfiguration. Angemeldet wird nur per Session: Die SPA schickt E-Mail und Passwort an
 * {@code POST /api/anmeldung}, das Backend holt die Tokens direkt bei Keycloak ({@link Anmeldung}),
 * das Frontend erhält nur ein Session-Cookie. Es gibt keine Weiterleitung zu Keycloak und bewusst
 * keine Anmeldung per Bearer-Token (kein Resource Server, siehe ADR 0009).
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

	/** Verbindet Filter und Provider der anonymen Anmeldung in der Kette für {@code /actuator/**}. */
	private static final String ANONYM_SCHLUESSEL = UUID.randomUUID().toString();

	private static final String[] OPENAPI_PATHS = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

	/**
	 * {@code /actuator/**} ohne Session: Die SPA fragt den Systemstatus alle 30 s ab und schickt dabei das
	 * Session-Cookie mit. Läse die Kette die Session, würde Spring Session sie bei jeder Abfrage verlängern und ein
	 * offener Tab hielte die Sitzung bis *SSO Session Max* am Leben (#217). Hier wird daher weder die Session gelesen
	 * noch die Keycloak-Sitzung erneuert; öffentlich sind nur Health und Info. Ein Test prüft, dass der letzte Zugriff
	 * der Session dabei gleich bleibt ({@code SitzungControllerTests}).
	 */
	@Bean
	@Order(1)
	SecurityFilterChain actuatorFilterChain(HttpSecurity http, CsrfTokenRepository csrfTokenRepository,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver fehlerBehandlung) throws Exception {
		http.securityMatcher("/actuator/**")
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
						.anyRequest().denyAll())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.securityContext(context -> context.securityContextRepository(new RequestAttributeSecurityContextRepository()))
				.requestCache(cache -> cache.requestCache(new NullRequestCache()))
				.anonymous(anonym -> anonym.key(ANONYM_SCHLUESSEL).authenticationFilter(anonymOhneSession()))
				// Wie in der Hauptkette: Die SPA holt sich hier (Systemstatus der Login-Seite) das XSRF-TOKEN-Cookie
				// für ihren ersten POST. Das Repository speichert im Cookie, nicht in der Session.
				.csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
				.logout(AbstractHttpConfigurer::disable)
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint((request, response, e) -> fehlerBehandlung.resolveException(request, response, null, e))
						.accessDeniedHandler((request, response, e) -> fehlerBehandlung.resolveException(request, response, null, e)));
		return http.build();
	}

	/**
	 * Wie der Standard, nur ohne {@code WebAuthenticationDetails}: Die lesen die Session-ID und holen dafür die
	 * Session.
	 */
	private static AnonymousAuthenticationFilter anonymOhneSession() {
		var filter = new AnonymousAuthenticationFilter(ANONYM_SCHLUESSEL);
		filter.setAuthenticationDetailsSource(request -> null);
		return filter;
	}

	/**
	 * Spring MVC liest bei jedem Request die Flash-Attribute aus der Session ({@code SessionFlashMapManager}) und
	 * verlängert sie damit, auch unter {@code /actuator/**}. Die API leitet nie weiter, braucht also keine
	 * Flash-Attribute; dieser Ersatz fasst die Session nicht an.
	 */
	@Bean(DispatcherServlet.FLASH_MAP_MANAGER_BEAN_NAME)
	FlashMapManager flashMapManager() {
		return new FlashMapManager() {

			@Override
			public FlashMap retrieveAndUpdate(HttpServletRequest request, HttpServletResponse response) {
				return null;
			}

			@Override
			public void saveOutputFlashMap(FlashMap flashMap, HttpServletRequest request, HttpServletResponse response) {
				// Keine Flash-Attribute, siehe oben.
			}

		};
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, KomponentenAbfrage komponentenAbfrage,
			KeycloakTokenClient tokenClient, Sitzungserneuerung sitzungserneuerung,
			CsrfTokenRepository csrfTokenRepository,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver fehlerBehandlung,
			@Value("${haushaltsbuch.security.openapi-public:false}") boolean openApiPublic, Clock clock)
			throws Exception {
		http.authorizeHttpRequests(auth -> {
			if (openApiPublic) {
				auth.requestMatchers(OPENAPI_PATHS).permitAll();
			}
			// Eigenes Registrierungsformular der SPA; legt das Konto über die Keycloak Admin API an.
			auth.requestMatchers(HttpMethod.POST, "/api/registrierung", "/api/anmeldung").permitAll();
			// Passwortrichtlinie für das Registrierungsformular (ADR 0026).
			auth.requestMatchers(HttpMethod.GET, "/api/nutzer/passwortrichtlinie").permitAll();
			// Fachmodule nur mit gebuchter Komponente, sonst 403.
			for (Komponente komponente : Komponente.values()) {
				auth.requestMatchers(komponente.apiPfad() + "/**").access(gebucht(Set.of(komponente), komponentenAbfrage));
			}
			// Module, die mehrere Komponenten nutzen (Kategorienkatalog), mit einer davon.
			for (GemeinsamerBereich bereich : GemeinsamerBereich.values()) {
				auth.requestMatchers(bereich.apiPfad() + "/**").access(gebucht(bereich.komponenten(), komponentenAbfrage));
			}
			auth.requestMatchers("/api/**").authenticated();
			auth.anyRequest().authenticated();
		});

		// Restzeit der Sitzung in jeder Antwort unter /api/** (Header Sitzung-Rest, Sitzung-Max-Rest); außen, damit
		// sie den Stand nach dem Request zeigt.
		http.addFilterBefore(new SitzungRestzeitFilter(clock), SecurityContextHolderFilter.class);
		// Prüft bei Session-Anmeldungen regelmäßig, ob die Sitzung bei Keycloak noch besteht.
		http.addFilterBefore(new SitzungErneuernFilter(sitzungserneuerung), SecurityContextHolderFilter.class);
		// Keycloak-ID im Log-Kontext, sobald die Anmeldung geprüft ist.
		http.addFilterAfter(new NutzerImLogFilter(), AuthorizationFilter.class);

		// POST /api/abmeldung beendet die Session im Backend und die Sitzung bei Keycloak.
		http.logout(logout -> logout
				.logoutUrl("/api/abmeldung")
				.addLogoutHandler(new KeycloakLogoutHandler(tokenClient))
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));

		// Keycloak-Rollen werden bewusst nicht ausgewertet; der Zugriff auf Fachmodule hängt an den
		// gebuchten Komponenten. Werden später Rollen gebraucht (z. B. Admin-Bereich): Keycloak liefert
		// sie im Access Token unter "realm_access.roles" bzw. "resource_access.<client-id>.roles".
		// Dann in Anmeldung die Authorities des DefaultOidcUser daraus befüllen (und bei der
		// Erneuerung der Sitzung aktualisieren).

		// Ohne Anmeldung 401, ohne Berechtigung oder CSRF-Token 403; eine Login-Seite im Backend gibt es
		// nicht. Die Antwort schreibt die zentrale Fehlerbehandlung (shared.fehler) als ProblemDetail.
		// Kein Merken der abgewiesenen Anfrage für eine Weiterleitung nach dem Login: Die gibt es nicht, und der
		// Standard legte dafür bei jeder 401 ohne Anmeldung eine Session an (#400).
		http.requestCache(cache -> cache.requestCache(new NullRequestCache()));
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
	 * Erlaubt den Zugriff nur, wenn der angemeldete Nutzer eine der Komponenten gebucht hat. Die
	 * Komponenten werden bei jeder Anfrage gelesen, damit Änderungen ab der nächsten greifen. Anonyme
	 * Anfragen werden abgelehnt und erhalten über den Entry Point 401.
	 */
	private static AuthorizationManager<RequestAuthorizationContext> gebucht(Set<Komponente> komponenten,
			KomponentenAbfrage komponentenAbfrage) {
		return (authentication, kontext) -> new AuthorizationDecision(AngemeldeterNutzer.id(authentication.get())
				.map(id -> komponentenAbfrage.komponentenVon(id).stream().anyMatch(komponenten::contains))
				.orElse(false));
	}

}
