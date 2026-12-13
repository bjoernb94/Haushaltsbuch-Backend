package de.bochmann.haushaltsbuch.shared.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

import java.util.List;

import static de.bochmann.haushaltsbuch.shared.openapi.Schemas.typ;

/**
 * Anmeldung in der OpenAPI: Session-Cookie und CSRF-Header als Security-Schemes und je Operation, die Header mit der
 * Restzeit der Sitzung an jeder Antwort und die Abmeldung, die die Security-Filterkette bereitstellt. Öffentliche
 * Endpunkte markiert der Controller mit {@code @SecurityRequirements} ohne Inhalt.
 */
final class Anmeldebeschreibung {

	static final String SESSION = "session";

	static final String CSRF = "csrf";

	/** Header mit der Restzeit der Sitzung, siehe {@code SitzungRestzeitFilter}. */
	static final String SITZUNG_REST = "Sitzung-Rest";

	static final String SITZUNG_MAX_REST = "Sitzung-Max-Rest";

	private static final String ABMELDUNG = "/api/abmeldung";

	private Anmeldebeschreibung() {
	}

	/** Security-Schemes, Sitzungs-Header und {@code POST /api/abmeldung}; vor {@link #sicherheit}. */
	static void beschreiben(OpenAPI openApi) {
		komponenten(openApi.getComponents());
		abmeldung(openApi);
	}

	/**
	 * Öffentlich ist eine Operation, deren Anforderungen keine Session enthalten. Gilt vor {@link #sicherheit}
	 * (springdoc: {@code null} geschützt, leere Liste aus {@code @SecurityRequirements}) wie danach.
	 */
	static boolean oeffentlich(Operation operation) {
		return operation.getSecurity() != null
				&& operation.getSecurity().stream().noneMatch(anforderung -> anforderung.containsKey(SESSION));
	}

	static boolean schreibend(PathItem.HttpMethod methode) {
		return methode != PathItem.HttpMethod.GET && methode != PathItem.HttpMethod.HEAD
				&& methode != PathItem.HttpMethod.OPTIONS;
	}

	/** Session-Cookie bei geschützten, CSRF-Header bei schreibenden Operationen. */
	static void sicherheit(PathItem.HttpMethod methode, Operation operation) {
		var anmeldung = new SecurityRequirement();
		if (!oeffentlich(operation)) {
			anmeldung.addList(SESSION);
		}
		if (schreibend(methode)) {
			anmeldung.addList(CSRF);
		}
		operation.setSecurity(anmeldung.isEmpty() ? List.of() : List.of(anmeldung));
	}

	/**
	 * Restzeit der Sitzung an jeder Antwort unter {@code /api/}, auch an Fehlerantworten, solange die Session danach
	 * noch besteht; nach der Abmeldung und bei 401 gibt es keine. Daher nach {@link Fehlerantworten#ergaenzen}.
	 */
	static void sitzungsHeader(String pfad, Operation operation) {
		if (!pfad.startsWith("/api/") || pfad.equals(ABMELDUNG)) {
			return;
		}
		operation.getResponses().forEach((status, antwort) -> {
			if (!status.equals("401")) {
				antwort
						.addHeaderObject(SITZUNG_REST, new Header().$ref(SITZUNG_REST))
						.addHeaderObject(SITZUNG_MAX_REST, new Header().$ref(SITZUNG_MAX_REST));
			}
		});
	}

	private static void komponenten(Components components) {
		components.addSecuritySchemes(SESSION, new SecurityScheme()
				.type(SecurityScheme.Type.APIKEY)
				.in(SecurityScheme.In.COOKIE)
				.name("SESSION") // Spring Session, siehe SitzungsspeicherConfig
				.description("Session-Cookie, gesetzt von POST /api/anmeldung bzw. POST /api/registrierung."));
		components.addSecuritySchemes(CSRF, new SecurityScheme()
				.type(SecurityScheme.Type.APIKEY)
				.in(SecurityScheme.In.HEADER)
				.name("X-XSRF-TOKEN")
				.description("Wert des Cookies XSRF-TOKEN; Pflicht bei jeder schreibenden Anfrage."));
		components.addHeaders(SITZUNG_REST, new Header()
				.description("Sekunden bis zum Ablauf der Sitzung wegen Inaktivität; jeder Request auf /api/** und "
						+ "POST /api/sitzung/verlaengern lassen die Zeit neu beginnen. Nur mit angemeldeter Session.")
				.schema(typ("integer")));
		components.addHeaders(SITZUNG_MAX_REST, new Header()
				.description("Sekunden bis zum festen Ende der Sitzung (SSO Session Max), lässt sich nicht verlängern. "
						+ "Nur mit angemeldeter Session.")
				.schema(typ("integer")));
	}

	/**
	 * {@code POST /api/abmeldung} stellt die Security-Filterkette bereit, nicht ein Controller. Der
	 * Logout-Filter läuft vor der Zugriffsprüfung: Ohne Anmeldung kommt ebenfalls 204, daher wie ein
	 * öffentlicher Endpunkt beschrieben (nur CSRF-Token).
	 */
	private static void abmeldung(OpenAPI openApi) {
		openApi.getPaths().addPathItem(ABMELDUNG, new PathItem().post(new Operation()
				.tags(List.of("Anmeldung"))
				.operationId("abmelden")
				.summary("Beendet die Session im Backend und die Sitzung bei Keycloak; ohne Anmeldung ebenfalls 204.")
				.security(List.of())
				.responses(new ApiResponses().addApiResponse("204", new ApiResponse().description("No Content")))));
	}

}
