package de.bochmann.haushaltsbuch.shared.security;

import de.bochmann.haushaltsbuch.shared.security.AnmeldungFehlgeschlagenException.Grund;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Meldet einen Nutzer mit E-Mail und Passwort an, ohne Weiterleitung zu Keycloak: Das Backend
 * holt die Tokens direkt bei Keycloak und legt die Session an. Die SPA erhält nur das
 * Session-Cookie.
 * <p>
 * Der angemeldete Nutzer ist wie beim OIDC-Login ein {@link DefaultOidcUser};
 * {@link org.springframework.security.core.Authentication#getName()} liefert den Claim {@code sub}.
 * <p>
 * Angemeldet wird nur, wer im Backend als Nutzer registriert ist; einen Haushalt braucht er nicht, den richtet er
 * nach der Anmeldung ein (Schritt 2 der Registrierung, #223). Ein Konto, das nur in Keycloak existiert (Abbruch bei
 * der Registrierung, von Hand angelegt), wird abgewiesen und bei Keycloak gleich wieder abgemeldet, statt halb
 * angemeldet zu bleiben.
 * <p>
 * Außerdem für Endpunkte anderer Module: das Passwort des angemeldeten Nutzers prüfen
 * ({@link #passwortPruefen}) und seine Session beenden ({@link #beenden}), z.&nbsp;B. beim Löschen des Kontos.
 */
public class Anmeldung {

	/**
	 * Fehlercode, wenn Keycloak das Konto gesperrt hat ({@link Grund#GESPERRT}, 403); auch für andere Endpunkte, die
	 * das Passwort prüfen.
	 */
	public static final String ANMELDUNG_GESPERRT = "ANMELDUNG_GESPERRT";

	private static final Logger log = LoggerFactory.getLogger(Anmeldung.class);

	private final KeycloakTokenClient tokenClient;

	private final KeycloakRealm realm;

	private final NutzerAbfrage nutzerAbfrage;

	private final SessionAuthenticationStrategy sessionStrategie;

	private final LogoutHandler sessionBeenden;

	private final Clock clock;

	private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

	private final SecurityContextHolderStrategy securityContextHolderStrategy =
			SecurityContextHolder.getContextHolderStrategy();

	Anmeldung(KeycloakTokenClient tokenClient, KeycloakRealm realm, NutzerAbfrage nutzerAbfrage,
			SessionAuthenticationStrategy sessionStrategie, CsrfTokenRepository csrfTokenRepository, Clock clock) {
		this.tokenClient = tokenClient;
		this.clock = clock;
		this.realm = realm;
		this.nutzerAbfrage = nutzerAbfrage;
		this.sessionStrategie = sessionStrategie;
		// Wie die Abmeldung über Spring Security (POST /api/abmeldung): Session und SecurityContext weg, CSRF-Token neu.
		var securityContext = new SecurityContextLogoutHandler();
		var csrf = new CsrfLogoutHandler(csrfTokenRepository);
		this.sessionBeenden = (request, response, authentication) -> {
			securityContext.logout(request, response, authentication);
			csrf.logout(request, response, authentication);
		};
	}

	/**
	 * @throws AnmeldungFehlgeschlagenException wenn Keycloak die Anmeldedaten ablehnt oder es zum Konto
	 *         im Backend keinen Nutzer gibt ({@link Grund#KONTO_UNVOLLSTAENDIG})
	 * @throws de.bochmann.haushaltsbuch.shared.fehler.KeycloakNichtErreichbarException wenn Keycloak nicht
	 *         rechtzeitig antwortet, auch beim Lesen der Sitzungsdauer des Realms
	 */
	public void anmelden(String email, String passwort, HttpServletRequest request, HttpServletResponse response) {
		// Etwas vor Keycloak gemessen: Das Ende liegt dann eher zu früh als zu spät.
		Instant beginn = clock.instant();
		var anmeldedaten = tokenClient.anmelden(email, passwort);
		var nutzer = new DefaultOidcUser(List.of(), anmeldedaten.idToken(), IdTokenClaimNames.SUB);
		var authentication = new OAuth2AuthenticationToken(nutzer, nutzer.getAuthorities(), "keycloak");
		// Erst nach der Passwortprüfung: Wer das Passwort nicht kennt, erfährt nichts über das Konto.
		if (!AngemeldeterNutzer.id(authentication).map(nutzerAbfrage::istRegistriert).orElse(false)) {
			abweisen(nutzer.getSubject(), anmeldedaten.tokens());
		}
		KeycloakSitzung sitzung;
		try {
			sitzung = new KeycloakSitzung(anmeldedaten.tokens(), beginn.plus(realm.sitzungHoechstdauer()));
		}
		catch (RuntimeException e) {
			// Ohne bekanntes Ende keine Anmeldung; die Sitzung bei Keycloak nicht offen lassen.
			sitzungBeenden(nutzer.getSubject(), anmeldedaten.tokens());
			throw e;
		}

		// Neue Session-ID und neues CSRF-Token, wie beim Login über Spring Security selbst.
		sessionStrategie.onAuthentication(authentication, request, response);
		var context = securityContextHolderStrategy.createEmptyContext();
		context.setAuthentication(authentication);
		securityContextHolderStrategy.setContext(context);
		securityContextRepository.saveContext(context, request, response);
		request.getSession().setAttribute(KeycloakSitzung.ATTRIBUT, sitzung);
	}

	/**
	 * Prüft das Passwort bei Keycloak, ohne anzumelden: Die dabei entstehende Sitzung bei Keycloak wird gleich wieder
	 * beendet (scheitert das, wird nur gewarnt, sie läuft dann von selbst ab). Fehlversuche zählen zur
	 * Brute-Force-Erkennung von Keycloak wie bei der Anmeldung.
	 *
	 * @param email die E-Mail des angemeldeten Nutzers aus seinen Claims
	 * @throws AnmeldungFehlgeschlagenException wenn Keycloak das Passwort ablehnt ({@link Grund#UNGUELTIG}) oder das
	 *         Konto gesperrt ist ({@link Grund#GESPERRT})
	 * @throws de.bochmann.haushaltsbuch.shared.fehler.KeycloakNichtErreichbarException wenn Keycloak nicht
	 *         rechtzeitig antwortet
	 */
	public void passwortPruefen(String email, String passwort) {
		var anmeldedaten = tokenClient.anmelden(email, passwort);
		try {
			tokenClient.abmelden(anmeldedaten.tokens().refreshToken());
		}
		catch (RuntimeException e) {
			log.warn("Keycloak-Sitzung der Passwortprüfung von Konto {} konnte nicht beendet werden.",
					anmeldedaten.idToken().getSubject(), e);
		}
	}

	/**
	 * Beendet die Session im Backend wie {@code POST /api/abmeldung}, ohne dessen Antwort zu schreiben, z.&nbsp;B. nach
	 * dem Löschen des Kontos.
	 *
	 * @param keycloakSitzungBeenden ob auch die Sitzung bei Keycloak beendet werden soll; nicht nötig, wenn das Konto
	 *        dort schon gelöscht ist. Scheitert das, wird nur gewarnt.
	 */
	public void beenden(HttpServletRequest request, HttpServletResponse response, boolean keycloakSitzungBeenden) {
		var authentication = securityContextHolderStrategy.getContext().getAuthentication();
		if (keycloakSitzungBeenden) {
			new KeycloakLogoutHandler(tokenClient).logout(request, response, authentication);
		}
		sessionBeenden.logout(request, response, authentication);
	}

	/** Beendet die eben begonnene Sitzung bei Keycloak; eine Session im Backend gibt es noch nicht. */
	private void abweisen(String kontoId, KeycloakTokens tokens) {
		// Keine E-Mail ins Log, die Keycloak-ID reicht dem Support (docs/betrieb.md, „Konten und Registrierung“).
		log.warn("Konto {} ist im Backend nicht registriert, Anmeldung abgewiesen.", kontoId);
		sitzungBeenden(kontoId, tokens);
		throw new AnmeldungFehlgeschlagenException(Grund.KONTO_UNVOLLSTAENDIG,
				"Account " + kontoId + " is not registered in the backend.");
	}

	/** Scheitert das, wird nur gewarnt; die Sitzung bei Keycloak läuft dann von selbst ab. */
	private void sitzungBeenden(String kontoId, KeycloakTokens tokens) {
		try {
			tokenClient.abmelden(tokens.refreshToken());
		}
		catch (RuntimeException e) {
			log.warn("Keycloak-Sitzung von Konto {} konnte nicht beendet werden.", kontoId, e);
		}
	}

}
