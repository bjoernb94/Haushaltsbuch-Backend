package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sitzung verlängern, bevor sie wegen Inaktivität abläuft. Die Restzeit steht in den Headern jeder Antwort
 * ({@link SitzungRestzeitFilter}), auch dieser.
 */
@RestController
@Tag(name = "Anmeldung")
@RequestMapping("/api/sitzung")
class SitzungController {

	private final Sitzungserneuerung erneuerung;

	SitzungController(Sitzungserneuerung erneuerung) {
		this.erneuerung = erneuerung;
	}

	/**
	 * Erneuert die Tokens bei Keycloak sofort, sodass Session-Timeout und *SSO Session Idle* neu beginnen. Das feste
	 * Ende (*SSO Session Max*) verschiebt sich nicht. Besteht die Sitzung bei Keycloak nicht mehr, endet die Session:
	 * 401.
	 */
	@PostMapping("/verlaengern")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = KeycloakNichtErreichbarException.CODE)
	void sitzungVerlaengern(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session == null || !erneuerung.jetztErneuern(session)) {
			throw new InsufficientAuthenticationException("No Keycloak session to renew.");
		}
	}

}
