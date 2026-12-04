package de.bochmann.haushaltsbuch.nutzer;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
	PasswortrichtlinieAntwort passwortrichtlinie() {
		return new PasswortrichtlinieAntwort(identitaetsanbieter.passwortregeln());
	}

}
