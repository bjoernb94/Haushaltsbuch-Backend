package de.bochmann.haushaltsbuch.nutzer;

import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.AngemeldeterNutzer;
import de.bochmann.haushaltsbuch.shared.security.Anmeldung;
import de.bochmann.haushaltsbuch.shared.security.AnmeldungFehlgeschlagenException;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Konto des angemeldeten Nutzers löschen, bestätigt mit dem Passwort (#16). {@code POST} statt {@code DELETE}, weil
 * das Passwort in den Body gehört. Ablauf siehe {@link KontoLoeschungService}; danach ist die Session in jedem Fall
 * beendet.
 */
@RestController
@Tag(name = "Nutzer")
@RequestMapping("/api/nutzer/ich/loeschung")
class KontoLoeschungController {

	private final KontoLoeschungService kontoLoeschungService;

	private final Anmeldung anmeldung;

	KontoLoeschungController(KontoLoeschungService kontoLoeschungService, Anmeldung anmeldung) {
		this.kontoLoeschungService = kontoLoeschungService;
		this.anmeldung = anmeldung;
	}

	/**
	 * Falsches Passwort: 400 mit Feldfehler an {@code passwort}, nicht 401 (die SPA leitet jedes 401 zur Anmeldung
	 * um). Antwortet Keycloak bei der Passwortprüfung nicht, wird nichts gelöscht (503).
	 */
	@PostMapping
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = Anmeldung.ANMELDUNG_GESPERRT)
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = Probleme.KEYCLOAK_NICHT_ERREICHBAR)
	KontoLoeschungAntwort kontoLoeschen(Authentication authentication,
			@Valid @RequestBody KontoLoeschungAnfrage anfrage, HttpServletRequest request,
			HttpServletResponse response) {
		boolean kontoGeloescht = kontoLoeschungService.loeschen(nutzerId(authentication), email(authentication),
				anfrage.passwort());
		// Ist das Konto gelöscht, hat Keycloak dessen Sitzungen schon beendet; sonst besteht die aus der Anmeldung noch.
		anmeldung.beenden(request, response, !kontoGeloescht);
		return new KontoLoeschungAntwort(kontoGeloescht);
	}

	/** {@link KontoLoeschungService} lässt nur das gesperrte Konto durch. */
	@ExceptionHandler
	ProblemDetail anmeldungFehlgeschlagen(AnmeldungFehlgeschlagenException e) {
		return Probleme.problem(HttpStatus.FORBIDDEN, Anmeldung.ANMELDUNG_GESPERRT,
				"Account is disabled or temporarily locked.");
	}

	private static UUID nutzerId(Authentication authentication) {
		// Kann nicht anonym erreicht werden (SecurityConfig), nur ein Token ohne gültiges sub.
		return AngemeldeterNutzer.id(authentication)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
	}

	/** Registrierte Nutzer haben immer eine E-Mail; fehlt sie, ist der Nutzer falsch angelegt (500). */
	private static String email(Authentication authentication) {
		if (AngemeldeterNutzer.claims(authentication).get("email") instanceof String email) {
			return email;
		}
		throw new IllegalStateException("Login token has no claim email.");
	}

}
