package de.bochmann.haushaltsbuch.nutzer.konto;

import de.bochmann.haushaltsbuch.shared.security.AngemeldeterNutzer;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/**
 * Profil des angemeldeten Nutzers. Name und E-Mail liegen in Keycloak und werden aus dem Token
 * der Anmeldung gelesen, ohne Aufruf bei Keycloak. Nutzer ändern diese Angaben nicht direkt in
 * Keycloak; ein späterer Profilbereich muss nach einer Änderung auch die Session aktualisieren.
 */
@RestController
@Tag(name = "Nutzer")
@RequestMapping("/api/nutzer/ich")
class ProfilController {

	/** Die ID wird nicht gebraucht; {@link NutzerId} weist nur ein Token ohne gültiges {@code sub} mit 401 ab. */
	@GetMapping
	ProfilAntwort meinProfil(@NutzerId UUID nutzerId, Authentication authentication) {
		Map<String, Object> claims = AngemeldeterNutzer.claims(authentication);
		return new ProfilAntwort(text(claims, "given_name"), text(claims, "family_name"), text(claims, "email"));
	}

	/**
	 * Registrierte Nutzer haben alle Angaben; in Keycloak legt niemand Nutzer von Hand an. Fehlt eine, ist
	 * der Nutzer falsch angelegt: Das ergibt 500 mit dem Grund im Log statt {@code null} in der Antwort.
	 */
	private static String text(Map<String, Object> claims, String name) {
		if (claims.get(name) instanceof String wert) {
			return wert;
		}
		throw new IllegalStateException("Login token has no claim " + name + ".");
	}

}
