package de.bochmann.haushaltsbuch.nutzer.registrierung;

import de.bochmann.haushaltsbuch.anmeldung.Anmeldung;
import de.bochmann.haushaltsbuch.anmeldung.EmailBereitsVergebenException;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.RegistrierungAbgelehntException;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Öffentlicher Endpunkt für das eigene Registrierungsformular der SPA. Nach erfolgreicher
 * Registrierung ist der Nutzer direkt angemeldet (Session-Cookie in der Antwort).
 */
@RestController
@Tag(name = "Anmeldung")
@RequestMapping("/api/registrierung")
class RegistrierungController {

	static final String EMAIL_BEREITS_VERGEBEN = "EMAIL_BEREITS_VERGEBEN";

	static final String REGISTRIERUNG_ABGELEHNT = "REGISTRIERUNG_ABGELEHNT";

	private static final Logger log = LoggerFactory.getLogger(RegistrierungController.class);

	private final RegistrierungService registrierungService;

	private final Anmeldung anmeldung;

	RegistrierungController(RegistrierungService registrierungService, Anmeldung anmeldung) {
		this.registrierungService = registrierungService;
		this.anmeldung = anmeldung;
	}

	@PostMapping
	@SecurityRequirements // öffentlich
	@ResponseStatus(HttpStatus.CREATED)
	@Fehlerantwort(status = HttpStatus.BAD_REQUEST, code = REGISTRIERUNG_ABGELEHNT)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = EMAIL_BEREITS_VERGEBEN)
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = KeycloakNichtErreichbarException.CODE)
	void registrieren(@Valid @RequestBody RegistrierungAnfrage anfrage, HttpServletRequest request,
			HttpServletResponse response) {
		UUID id = registrierungService.registrieren(anfrage);
		try {
			anmeldung.anmelden(anfrage.email(), anfrage.passwort(), request, response);
		}
		catch (RuntimeException e) {
			// Das Konto ist angelegt; die SPA merkt an der 401 von /api/nutzer/ich,
			// dass sich der Nutzer selbst anmelden muss.
			// Keine E-Mail ins Log, nur die Keycloak-ID (docs/entwicklung.md, „Logs“).
			log.warn("Konto {} registriert, automatische Anmeldung fehlgeschlagen.", id, e);
		}
	}

	@ExceptionHandler
	ProblemDetail emailBereitsVergeben(EmailBereitsVergebenException e) {
		return Probleme.problem(HttpStatus.CONFLICT, EMAIL_BEREITS_VERGEBEN, e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail registrierungAbgelehnt(RegistrierungAbgelehntException e) {
		return Probleme.problem(HttpStatus.BAD_REQUEST, REGISTRIERUNG_ABGELEHNT, e.getMessage());
	}

}
