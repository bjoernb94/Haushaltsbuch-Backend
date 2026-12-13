package de.bochmann.haushaltsbuch.anmeldung;

import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException.Grund;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Meldet einen Nutzer mit E-Mail und Passwort an, ohne Weiterleitung zu Keycloak: Das Backend
 * holt die Tokens direkt bei Keycloak und legt die Session an. Die SPA erhält nur das
 * Session-Cookie.
 * <p>
 * Der angemeldete Nutzer ist wie beim OIDC-Login ein
 * {@link org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser DefaultOidcUser};
 * {@link org.springframework.security.core.Authentication#getName()} liefert den Claim {@code sub}.
 * <p>
 * Angemeldet wird nur, wer im Backend als Nutzer registriert ist ({@link NutzerAbfrage}); einen Haushalt braucht er
 * nicht, den richtet er nach der Anmeldung ein (Schritt 2 der Registrierung, #223). Ein Konto, das nur in Keycloak
 * existiert (Abbruch bei der Registrierung, von Hand angelegt), wird abgewiesen und bei Keycloak gleich wieder
 * abgemeldet, statt halb angemeldet zu bleiben.
 * <p>
 * Außerdem für Endpunkte anderer Module: das Passwort des angemeldeten Nutzers prüfen
 * ({@link #passwortPruefen}) und seine Session beenden ({@link #beenden}), z.&nbsp;B. beim Löschen des Kontos.
 */
public interface Anmeldung {

	/**
	 * Fehlercode, wenn Keycloak das Konto gesperrt hat ({@link Grund#GESPERRT}, 403); auch für andere Endpunkte, die
	 * das Passwort prüfen.
	 */
	String ANMELDUNG_GESPERRT = "ANMELDUNG_GESPERRT";

	/**
	 * @throws AnmeldungFehlgeschlagenException wenn Keycloak die Anmeldedaten ablehnt oder es zum Konto
	 *         im Backend keinen Nutzer gibt ({@link Grund#KONTO_UNVOLLSTAENDIG})
	 * @throws KeycloakNichtErreichbarException wenn Keycloak nicht rechtzeitig antwortet, auch beim Lesen der
	 *         Sitzungsdauer des Realms
	 */
	void anmelden(String email, String passwort, HttpServletRequest request, HttpServletResponse response);

	/**
	 * Prüft das Passwort bei Keycloak, ohne anzumelden: Die dabei entstehende Sitzung bei Keycloak wird gleich wieder
	 * beendet (scheitert das, wird nur gewarnt, sie läuft dann von selbst ab). Fehlversuche zählen zur
	 * Brute-Force-Erkennung von Keycloak wie bei der Anmeldung.
	 *
	 * @param email die E-Mail des angemeldeten Nutzers aus seinen Claims
	 * @throws AnmeldungFehlgeschlagenException wenn Keycloak das Passwort ablehnt ({@link Grund#UNGUELTIG}) oder das
	 *         Konto gesperrt ist ({@link Grund#GESPERRT})
	 * @throws KeycloakNichtErreichbarException wenn Keycloak nicht rechtzeitig antwortet
	 */
	void passwortPruefen(String email, String passwort);

	/**
	 * Beendet die Session im Backend wie {@code POST /api/abmeldung}, ohne dessen Antwort zu schreiben, z.&nbsp;B. nach
	 * dem Löschen des Kontos.
	 *
	 * @param keycloakSitzungBeenden ob auch die Sitzung bei Keycloak beendet werden soll; nicht nötig, wenn das Konto
	 *        dort schon gelöscht ist. Scheitert das, wird nur gewarnt.
	 */
	void beenden(HttpServletRequest request, HttpServletResponse response, boolean keycloakSitzungBeenden);

}
