package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.EmailBereitsVergebenException;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.Kontoangaben;
import de.bochmann.haushaltsbuch.anmeldung.PasswortAbgelehntException;
import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;
import de.bochmann.haushaltsbuch.anmeldung.RegistrierungAbgelehntException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Legt Benutzerkonten über die Keycloak Admin REST API an, liest und löscht sie und liest die Passwortrichtlinie des
 * Realms. Der übergebene {@link RestClient} zeigt auf {@code .../admin/realms/<realm>} und authentifiziert sich als Service
 * Account (siehe {@link KeycloakConfig}).
 */
class KeycloakIdentitaetsanbieter implements Identitaetsanbieter {

	private static final Logger log = LoggerFactory.getLogger(KeycloakIdentitaetsanbieter.class);

	/**
	 * So lange gilt die gelesene Passwortrichtlinie. Der Endpunkt ist öffentlich und wird bei jedem Öffnen der
	 * Registrierung aufgerufen; eine Änderung im Realm darf dafür bis zu fünf Minuten brauchen.
	 */
	static final Duration GUELTIGKEIT_RICHTLINIE = Duration.ofMinutes(5);

	private final RestClient restClient;

	private final Clock clock;

	private volatile Richtlinie richtlinie;

	/**
	 * @param text {@code passwordPolicy} des Realms
	 * @param regeln nie leer
	 */
	private record Richtlinie(String text, List<Passwortregel> regeln, Instant gelesenAm) {
	}

	/** Antwort 400 von Keycloak, {@code fehler} ist dessen {@code error}, z.&nbsp;B. ein Message-Key. */
	private static final class Abgelehnt extends RuntimeException {

		private final @Nullable String fehler;

		Abgelehnt(@Nullable String fehler, String meldung) {
			super(meldung, null, false, false);
			this.fehler = fehler;
		}

	}

	KeycloakIdentitaetsanbieter(RestClient restClient, Clock clock) {
		this.restClient = restClient;
		this.clock = clock;
	}

	@Override
	public UUID benutzerAnlegen(String email, String passwort, String vorname, String name) {
		Map<String, Object> benutzer = Map.of(
				"username", email,
				"email", email,
				"firstName", vorname,
				"lastName", name,
				"enabled", true,
				"credentials", List.of(Map.of("type", "password", "value", passwort, "temporary", false)));

		try {
			return anlegen(benutzer, email);
		}
		catch (Abgelehnt e) {
			throw ablehnung(e);
		}
	}

	private UUID anlegen(Map<String, Object> benutzer, String email) {
		return KeycloakNichtErreichbarException.beiAufruf(() -> restClient.post()
				.uri("/users")
				.contentType(MediaType.APPLICATION_JSON)
				.body(benutzer)
				.exchange((request, response) -> {
					if (response.getStatusCode().isSameCodeAs(HttpStatus.CONFLICT)) {
						throw new EmailBereitsVergebenException(email);
					}
					if (response.getStatusCode().isSameCodeAs(HttpStatus.BAD_REQUEST)) {
						Map<?, ?> fehler = response.bodyTo(Map.class);
						throw new Abgelehnt(fehler != null && fehler.get("error") instanceof String f ? f : null,
								fehlermeldung(fehler));
					}
					if (!response.getStatusCode().is2xxSuccessful()) {
						throw new IllegalStateException(
								"Keycloak hat das Anlegen des Kontos mit Status %s beantwortet."
										.formatted(response.getStatusCode()));
					}
					return idAusLocation(response.getHeaders().getLocation());
				}));
	}

	/**
	 * Wegen der Passwortrichtlinie abgelehnt, wenn Keycloak eine Regel nennt, die in der Richtlinie steht; sonst
	 * eine allgemeine Ablehnung. Den Key loggen wir dann, er enthält keine personenbezogenen Daten.
	 */
	private RuntimeException ablehnung(Abgelehnt e) {
		if (KeycloakPasswortrichtlinie.istPasswortfehler(e.fehler)) {
			var regel = KeycloakPasswortrichtlinie.verletzteRegel(richtlinie().text(), e.fehler);
			if (regel.isPresent()) {
				return new PasswortAbgelehntException(regel.get(), e.getMessage());
			}
		}
		log.warn("Keycloak rejected the account with error {}, which matches no rule of the password policy.",
				e.fehler);
		return new RegistrierungAbgelehntException(e.getMessage());
	}

	/** 404 gilt als Erfolg: Das Konto ist weg, z.&nbsp;B. weil ein vorheriger Aufruf trotz Timeout gelöscht hat. */
	@Override
	public void benutzerLoeschen(UUID id) {
		KeycloakNichtErreichbarException.beiAufruf(() -> restClient.delete()
				.uri("/users/{id}", id)
				.retrieve()
				.onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (request, response) -> {
				})
				.toBodilessEntity());
	}

	@Override
	public Kontoangaben kontoLesen(UUID id) {
		Map<?, ?> konto = kontoAbrufen(id);
		if (konto == null) {
			throw new IllegalStateException("Account %s does not exist in Keycloak.".formatted(id));
		}
		return new Kontoangaben(angabe(konto, "email", id), angabe(konto, "firstName", id),
				angabe(konto, "lastName", id));
	}

	@Override
	public Optional<String> vornameLesen(UUID id) {
		Map<?, ?> konto = kontoAbrufen(id);
		if (konto != null && konto.get("firstName") instanceof String vorname && !vorname.isBlank()) {
			return Optional.of(vorname);
		}
		return Optional.empty();
	}

	/** @return {@code null}, wenn es das Konto nicht gibt (404), z.&nbsp;B. weil es gerade gelöscht wird */
	private @Nullable Map<?, ?> kontoAbrufen(UUID id) {
		return KeycloakNichtErreichbarException.beiAufruf(() -> restClient.get()
				.uri("/users/{id}", id)
				.exchange((request, response) -> {
					if (response.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
						return null;
					}
					if (!response.getStatusCode().is2xxSuccessful()) {
						throw new IllegalStateException("Keycloak hat das Lesen des Kontos %s mit Status %s beantwortet."
								.formatted(id, response.getStatusCode()));
					}
					return response.bodyTo(Map.class);
				}));
	}

	private static String angabe(@Nullable Map<?, ?> konto, String name, UUID id) {
		if (konto != null && konto.get(name) instanceof String wert && !wert.isBlank()) {
			return wert;
		}
		throw new IllegalStateException("Account %s has no %s in Keycloak.".formatted(id, name));
	}

	/**
	 * Liest die Richtlinie höchstens alle {@link #GUELTIGKEIT_RICHTLINIE} neu. Scheitert das, gibt es keine
	 * abgelaufene Richtlinie als Ersatz, sondern den Fehler (ADR 0026). Eine fehlende oder leere Richtlinie ist ein
	 * Fehler der Umgebung und wird nicht zwischengespeichert, damit eine Korrektur im Realm sofort wirkt (#212).
	 */
	@Override
	public List<Passwortregel> passwortregeln() {
		return richtlinie().regeln();
	}

	private Richtlinie richtlinie() {
		Richtlinie gelesen = richtlinie;
		Instant jetzt = clock.instant();
		if (gelesen == null || !jetzt.isBefore(gelesen.gelesenAm().plus(GUELTIGKEIT_RICHTLINIE))) {
			String text = richtlinieLesen();
			List<Passwortregel> regeln = KeycloakPasswortrichtlinie.regeln(text);
			if (text == null || regeln.isEmpty()) {
				throw new IllegalStateException("Keycloak returned no password policy with rules for the realm."
						+ " Either the service account lacks the role realm-management/view-realm (Keycloak then"
						+ " returns the realm without passwordPolicy) or the realm has no password policy.");
			}
			gelesen = new Richtlinie(text, regeln, jetzt);
			richtlinie = gelesen;
		}
		return gelesen;
	}

	/**
	 * Braucht die Rolle {@code realm-management/view-realm}. Ohne sie antwortet Keycloak 26 nicht mit 403, sondern mit
	 * einer gekürzten Darstellung des Realms ohne {@code passwordPolicy}; das sieht aus wie ein Realm ohne Richtlinie.
	 */
	private @Nullable String richtlinieLesen() {
		Map<?, ?> realm = KeycloakNichtErreichbarException.beiAufruf(
				() -> restClient.get().uri("").retrieve().body(Map.class));
		return realm != null && realm.get("passwordPolicy") instanceof String richtlinie ? richtlinie : null;
	}

	/** Keycloak liefert die ID des neuen Kontos nur im Location-Header ({@code .../users/<id>}). */
	private static UUID idAusLocation(URI location) {
		if (location == null) {
			throw new IllegalStateException("Keycloak hat keinen Location-Header geliefert.");
		}
		String pfad = location.getPath();
		return UUID.fromString(pfad.substring(pfad.lastIndexOf('/') + 1));
	}

	/** Keycloak meldet Fehler je nach Ursache unter unterschiedlichen Schlüsseln. */
	private static String fehlermeldung(Map<?, ?> fehler) {
		if (fehler != null) {
			for (String schluessel : List.of("error_description", "errorMessage", "error")) {
				if (fehler.get(schluessel) instanceof String meldung && !meldung.isBlank()) {
					return meldung;
				}
			}
		}
		return "Registration was rejected by Keycloak.";
	}

}
