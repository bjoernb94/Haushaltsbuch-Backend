package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 503 {@value KeycloakNichtErreichbarException#CODE} für alle Endpunkte, auch die anderer Module (z.&nbsp;B.
 * Registrierung). Vor der zentralen Fehlerbehandlung in {@code shared.fehler}, deren Handler für alle übrigen
 * Exceptions sonst greifen würde.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class KeycloakFehlerBehandlung {

	private static final Logger log = LoggerFactory.getLogger(KeycloakFehlerBehandlung.class);

	/** Erwartbarer Ausfall, daher nur WARN; die Ursache (Timeout o.&nbsp;ä.) steht im Log. */
	@ExceptionHandler
	ProblemDetail keycloakNichtErreichbar(KeycloakNichtErreichbarException e, HttpServletRequest request) {
		log.warn("Keycloak nicht erreichbar bei {} {}", request.getMethod(), request.getRequestURI(), e);
		return Probleme.problem(HttpStatus.SERVICE_UNAVAILABLE, KeycloakNichtErreichbarException.CODE,
				"Keycloak is not reachable.");
	}

}
