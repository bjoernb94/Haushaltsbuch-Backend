package de.bochmann.haushaltsbuch.nutzer.konto;

import de.bochmann.haushaltsbuch.shared.security.AngemeldeterNutzer;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Profil des angemeldeten Nutzers. Name und E-Mail liegen in Keycloak und werden aus dem Token
 * der Anmeldung gelesen, ohne Aufruf bei Keycloak. Nutzer ändern diese Angaben nicht direkt in
 * Keycloak; ein späterer Profilbereich muss nach einer Änderung auch die Session aktualisieren.
 * Sprache und Format liegen nur in der Datenbank (ADR 0036).
 */
@RestController
@Tag(name = "Nutzer")
@RequestMapping("/api/nutzer/ich")
class ProfilController {

	private final ProfilService profilService;

	ProfilController(ProfilService profilService) {
		this.profilService = profilService;
	}

	@GetMapping
	ProfilAntwort meinProfil(@NutzerId UUID nutzerId, Authentication authentication) {
		return profilService.profil(nutzerId, AngemeldeterNutzer.claims(authentication));
	}

	/** Ändert die Sprache des Kontos. Veraltete {@code version}: 409. */
	@PutMapping("/sprache")
	ProfilAntwort meineSpracheAendern(@NutzerId UUID nutzerId, Authentication authentication,
			@Valid @RequestBody NutzerSpracheAenderung aenderung) {
		return profilService.spracheAendern(nutzerId, AngemeldeterNutzer.claims(authentication),
				Sprache.aus(aenderung.sprache()), aenderung.version());
	}

	/** Ändert das Format des Kontos. Veraltete {@code version}: 409. */
	@PutMapping("/format")
	ProfilAntwort meinFormatAendern(@NutzerId UUID nutzerId, Authentication authentication,
			@Valid @RequestBody NutzerFormatAenderung aenderung) {
		return profilService.formatAendern(nutzerId, AngemeldeterNutzer.claims(authentication),
				Format.aus(aenderung.format()), aenderung.version());
	}

}
