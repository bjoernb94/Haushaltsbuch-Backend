package de.bochmann.haushaltsbuch.shared.fehler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;

/**
 * Zentrale Fehlerbehandlung: beantwortet allgemeine Fehler aller Module als {@link ProblemDetail}
 * mit Code (siehe {@link Probleme}).
 * <p>
 * Als {@link ResponseEntityExceptionHandler} deckt sie die Standardfehler von Spring MVC ab
 * (ungültiger Body, kaputtes JSON, unbekannter Pfad, falsche Methode …); deshalb ist
 * {@code spring.mvc.problemdetails.enabled} nicht gesetzt. 401 und 403 der Security-Filterkette
 * leitet {@code SecurityConfig} hierher weiter. Modulspezifische Fehler beantworten die Controller
 * des Moduls selbst; deren {@code @ExceptionHandler} haben Vorrang.
 */
@RestControllerAdvice
class FehlerBehandlung extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(FehlerBehandlung.class);

	/**
	 * Ungültiger Request-Body ({@code @Valid}): je Verstoß Feld, Constraint (z.&nbsp;B. {@code Size})
	 * und ihre {@link Regelparameter} (z.&nbsp;B. {@code min}), aus denen die SPA den Text
	 * bildet. Ein Feld kann mehrere Einträge haben.
	 */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = ex.getBody();
		problem.setDetail("Request contains invalid fields.");
		problem.setProperty(Probleme.CODE, Probleme.VALIDIERUNG);
		problem.setProperty("felder", ex.getBindingResult().getAllErrors().stream()
				.map(FehlerBehandlung::feldfehler)
				.toList());
		return handleExceptionInternal(ex, problem, headers, status, request);
	}

	/** Prüfung im Service oder Aggregatregeln vor dem Speichern, im selben Format wie {@code @Valid}. */
	@ExceptionHandler
	ProblemDetail ungueltigeEingabe(UngueltigeEingabeException e) {
		ProblemDetail problem = Probleme.problem(HttpStatus.BAD_REQUEST, Probleme.VALIDIERUNG, e.getMessage());
		problem.setProperty("felder", e.getVerstoesse());
		return problem;
	}

	/**
	 * Verstößt ein Aggregat erst beim Commit gegen seine Regeln (Service ohne {@code flush()}), verpackt Spring die
	 * {@link UngueltigeEingabeException}; sie ergibt trotzdem 400. Andere Fehler beim Commit sind unerwartet.
	 */
	@ExceptionHandler
	ProblemDetail commitFehlgeschlagen(TransactionSystemException e, HttpServletRequest request) {
		for (Throwable ursache = e.getCause(); ursache != null; ursache = ursache.getCause()) {
			if (ursache instanceof UngueltigeEingabeException ungueltig) {
				return ungueltigeEingabe(ungueltig);
			}
		}
		if (verletzteRegel(e) != null) {
			return datenbankregel(e, request);
		}
		return unerwartet(e, request);
	}

	/**
	 * Die Datenbank lehnt ab, was die Anwendung durchgelassen hat (ADR 0024: letzte Absicherung). Ein
	 * {@code UNIQUE}-Verstoß entsteht, wenn zwei gleichzeitig dasselbe anlegen; die Anwendung kann das nicht sehen,
	 * daher 409 {@code KONFLIKT}. Jeder andere Verstoß ({@code CHECK}, {@code NOT NULL}, Fremdschlüssel) heißt, dass
	 * eine Regel in der Anwendung fehlt: 500 und ERROR mit dem Namen des Constraints. Die Werte der Zeile stehen nicht
	 * in der Meldung ({@code logServerErrorDetail: false} in {@code application.yml}), sie können persönliche Daten
	 * enthalten.
	 */
	@ExceptionHandler
	ProblemDetail datenbankregelVerletzt(DataIntegrityViolationException e, HttpServletRequest request) {
		return datenbankregel(e, request);
	}

	private ProblemDetail datenbankregel(Exception e, HttpServletRequest request) {
		ConstraintViolationException regel = verletzteRegel(e);
		if (regel != null && regel.getKind() == ConstraintKind.UNIQUE) {
			log.info("Eindeutigkeit {} verletzt bei {} {}", regel.getConstraintName(), request.getMethod(),
					request.getRequestURI());
			return Probleme.problem(HttpStatus.CONFLICT, Probleme.KONFLIKT,
					"The data was created or modified in the meantime.");
		}
		log.error("Datenbankregel {} ({}) verletzt bei {} {}, die Prüfung in der Anwendung fehlt",
				regel != null ? regel.getConstraintName() : null, regel != null ? regel.getKind() : null,
				request.getMethod(), request.getRequestURI(), e);
		return Probleme.problem(HttpStatus.INTERNAL_SERVER_ERROR, Probleme.INTERNER_FEHLER,
				"An unexpected error occurred.");
	}

	private static @Nullable ConstraintViolationException verletzteRegel(Throwable e) {
		for (Throwable ursache = e; ursache != null; ursache = ursache.getCause()) {
			if (ursache instanceof ConstraintViolationException regel) {
				return regel;
			}
		}
		return null;
	}

	/**
	 * Ergänzt den Code bei Fehlern, die Spring ohne eigenen Code meldet. Den {@link ProblemDetail}
	 * legt oft erst {@code super} an (dann ist {@code body} hier noch {@code null}).
	 */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		ResponseEntity<Object> antwort = super.handleExceptionInternal(ex, body, headers, statusCode, request);
		if (antwort != null && antwort.getBody() instanceof ProblemDetail problem
				&& (problem.getProperties() == null || !problem.getProperties().containsKey(Probleme.CODE))) {
			problem.setProperty(Probleme.CODE, Probleme.standardcode(statusCode));
		}
		return antwort;
	}

	@ExceptionHandler
	ProblemDetail nichtAngemeldet(AuthenticationException e) {
		return Probleme.problem(HttpStatus.UNAUTHORIZED, Probleme.NICHT_ANGEMELDET, "Authentication required.");
	}

	@ExceptionHandler
	ProblemDetail keinZugriff(AccessDeniedException e) {
		if (e instanceof CsrfException) {
			return Probleme.problem(HttpStatus.FORBIDDEN, Probleme.CSRF_TOKEN_UNGUELTIG,
					"Invalid or missing CSRF token.");
		}
		return Probleme.problem(HttpStatus.FORBIDDEN, Probleme.KEIN_ZUGRIFF, "Access denied.");
	}

	/**
	 * Zwei Änderungen am selben Datensatz zur gleichen Zeit; die zweite scheitert beim Speichern an
	 * {@code @Version}. Veraltete Versionen vom Client meldet schon {@link KonfliktException}.
	 */
	@ExceptionHandler
	ProblemDetail konflikt(ObjectOptimisticLockingFailureException e) {
		return Probleme.problem(HttpStatus.CONFLICT, Probleme.KONFLIKT, "The data was modified in the meantime.");
	}

	/** Erwartbarer Ausfall, daher nur WARN; die Ursache (Timeout o.&nbsp;ä.) steht im Log. */
	@ExceptionHandler
	ProblemDetail keycloakNichtErreichbar(KeycloakNichtErreichbarException e, HttpServletRequest request) {
		log.warn("Keycloak nicht erreichbar bei {} {}", request.getMethod(), request.getRequestURI(), e);
		return Probleme.problem(HttpStatus.SERVICE_UNAVAILABLE, Probleme.KEYCLOAK_NICHT_ERREICHBAR,
				"Keycloak is not reachable.");
	}

	/** Unerwartete Fehler: ohne Interna antworten, Details nur ins Log. */
	@ExceptionHandler
	ProblemDetail unerwartet(Exception e, HttpServletRequest request) {
		log.error("Unerwarteter Fehler bei {} {}", request.getMethod(), request.getRequestURI(), e);
		return Probleme.problem(HttpStatus.INTERNAL_SERVER_ERROR, Probleme.INTERNER_FEHLER,
				"An unexpected error occurred.");
	}

	/**
	 * {@code feld} ist bei Constraints auf der ganzen Klasse {@code null}, außer der Validator hängt den Verstoß an ein
	 * Feld ({@code addPropertyNode}).
	 */
	private static Verstoss feldfehler(ObjectError fehler) {
		String feld = fehler instanceof FieldError feldFehler ? feldFehler.getField() : null;
		Map<String, Object> parameter = fehler.contains(ConstraintViolation.class)
				? Regelparameter.parameter(fehler.unwrap(ConstraintViolation.class).getConstraintDescriptor())
				: Map.of();
		return new Verstoss(feld, fehler.getCode(), parameter);
	}

}
