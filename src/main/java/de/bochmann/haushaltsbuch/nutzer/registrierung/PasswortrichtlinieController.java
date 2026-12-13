package de.bochmann.haushaltsbuch.nutzer.registrierung;

import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Passwortrichtlinie des Realms für die SPA (ADR 0026): Sie prüft damit vor dem Absenden, bei der Registrierung und
 * später beim Ändern des Passworts. Öffentlich, weil die Registrierung ohne Anmeldung läuft.
 */
@RestController
@Tag(name = "Nutzer")
class PasswortrichtlinieController {

	private final Identitaetsanbieter identitaetsanbieter;

	PasswortrichtlinieController(Identitaetsanbieter identitaetsanbieter) {
		this.identitaetsanbieter = identitaetsanbieter;
	}

	@GetMapping("/api/nutzer/passwortrichtlinie")
	@SecurityRequirements // öffentlich
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = KeycloakNichtErreichbarException.CODE)
	PasswortrichtlinieAntwort passwortrichtlinie() {
		return new PasswortrichtlinieAntwort(identitaetsanbieter.passwortregeln());
	}

}
