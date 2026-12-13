package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Liest Einstellungen des Realms über die Admin API, bisher nur *SSO Session Max*: Die Token-Antwort nennt nur, wann
 * das Refresh Token abläuft, nicht wann die Sitzung spätestens endet. Gelesen wird erst bei Bedarf (der Start braucht
 * Keycloak nicht) und dann {@link #GUELTIGKEIT} lang zwischengespeichert.
 */
public class KeycloakRealm {

	/** Eine Änderung im Realm darf bis dahin brauchen; betrifft ohnehin nur neue Anmeldungen. */
	static final Duration GUELTIGKEIT = Duration.ofMinutes(10);

	private final RestClient restClient;

	private final Clock clock;

	private volatile Gelesen gelesen;

	private record Gelesen(Duration sitzungHoechstdauer, Instant gelesenAm) {
	}

	/** @param restClient zeigt auf {@code .../admin/realms/<realm>} ({@link KeycloakAdminClient}) */
	KeycloakRealm(RestClient restClient, Clock clock) {
		this.restClient = restClient;
		this.clock = clock;
	}

	/**
	 * {@code ssoSessionMaxLifespan}: so lange hält eine Sitzung höchstens, auch mit Aktivität.
	 *
	 * @throws KeycloakNichtErreichbarException wenn Keycloak nicht rechtzeitig antwortet
	 * @throws IllegalStateException wenn der Wert fehlt, z.&nbsp;B. weil dem Service Account die Rolle
	 *         {@code realm-management/view-realm} fehlt (Keycloak liefert dann eine gekürzte Darstellung des Realms)
	 */
	public Duration sitzungHoechstdauer() {
		Gelesen aktuell = gelesen;
		Instant jetzt = clock.instant();
		if (aktuell == null || !jetzt.isBefore(aktuell.gelesenAm().plus(GUELTIGKEIT))) {
			aktuell = new Gelesen(lesen(), jetzt);
			gelesen = aktuell;
		}
		return aktuell.sitzungHoechstdauer();
	}

	private Duration lesen() {
		Map<?, ?> realm = KeycloakNichtErreichbarException.beiAufruf(
				() -> restClient.get().uri("").retrieve().body(Map.class));
		if (realm != null && realm.get("ssoSessionMaxLifespan") instanceof Number sekunden && sekunden.longValue() > 0) {
			return Duration.ofSeconds(sekunden.longValue());
		}
		throw new IllegalStateException("Keycloak returned no ssoSessionMaxLifespan for the realm."
				+ " The service account probably lacks the role realm-management/view-realm.");
	}

}
