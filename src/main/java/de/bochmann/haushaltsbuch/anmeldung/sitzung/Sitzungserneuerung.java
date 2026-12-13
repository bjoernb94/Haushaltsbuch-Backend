package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokenClient;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientException;

import java.time.Clock;

/**
 * Erneuert die Keycloak-Sitzung in einer HTTP-Session: von selbst, sobald das Access Token abläuft
 * ({@link SitzungErneuernFilter}), oder sofort auf Wunsch ({@code POST /api/sitzung/verlaengern}). Lehnt Keycloak
 * ab (Sitzung abgelaufen oder beendet, Konto deaktiviert), wird die Session beendet.
 * <p>
 * Parallele Requests derselben Session können beide erneuern: Mit Spring Session lädt jeder Request die Session
 * selbst aus der Datenbank, auch auf verschiedenen Instanzen, eine Sperre im Speicher sähe die Erneuerung des anderen
 * nicht. Das ist harmlos, solange Keycloak Refresh Tokens nicht rotiert (Realm: *Revoke Refresh Token* aus); es gilt
 * die zuletzt gespeicherte Erneuerung, beide Tokens sind gültig.
 */
class Sitzungserneuerung {

	private static final Logger log = LoggerFactory.getLogger(Sitzungserneuerung.class);

	private final KeycloakTokenClient tokenClient;

	private final Clock clock;

	Sitzungserneuerung(KeycloakTokenClient tokenClient, Clock clock) {
		this.tokenClient = tokenClient;
		this.clock = clock;
	}

	/**
	 * Erneuert, wenn das Access Token (bald) abläuft. Ist Keycloak nicht erreichbar, bleibt alles, wie es ist, und
	 * der nächste Request versucht es erneut: nicht alle abmelden, nur weil Keycloak kurz weg ist.
	 */
	void erneuernFallsNoetig(HttpSession session) {
		if (!(session.getAttribute(KeycloakSitzung.ATTRIBUT) instanceof KeycloakSitzung sitzung)
				|| !sitzung.mussErneuertWerden(clock.instant())) {
			return;
		}
		try {
			erneuern(session, sitzung);
		}
		catch (AnmeldungFehlgeschlagenException e) {
			// Session ist beendet, der Request läuft anonym weiter.
		}
		catch (KeycloakNichtErreichbarException | RestClientException e) {
			log.warn("Keycloak-Sitzung konnte nicht erneuert werden.", e);
		}
	}

	/**
	 * Erneuert sofort, sodass Session-Timeout und *SSO Session Idle* neu beginnen.
	 *
	 * @return {@code false}, wenn es nichts zu erneuern gibt: keine Keycloak-Sitzung in der Session oder Keycloak
	 *         hat abgelehnt (die Session ist dann beendet)
	 * @throws KeycloakNichtErreichbarException wenn Keycloak nicht rechtzeitig antwortet; die Session bleibt
	 */
	boolean jetztErneuern(HttpSession session) {
		if (!(session.getAttribute(KeycloakSitzung.ATTRIBUT) instanceof KeycloakSitzung sitzung)) {
			return false;
		}
		try {
			erneuern(session, sitzung);
			return true;
		}
		catch (AnmeldungFehlgeschlagenException e) {
			return false;
		}
	}

	private void erneuern(HttpSession session, KeycloakSitzung sitzung) {
		try {
			session.setAttribute(KeycloakSitzung.ATTRIBUT, sitzung.mit(tokenClient.erneuern(sitzung.refreshToken())));
		}
		catch (AnmeldungFehlgeschlagenException e) {
			log.info("Keycloak-Sitzung besteht nicht mehr ({}), Nutzer wird abgemeldet.", e.getMessage());
			session.invalidate();
			throw e;
		}
	}

}
