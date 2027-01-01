package de.bochmann.haushaltsbuch.shared.openapi;

import de.bochmann.haushaltsbuch.shared.GemeinsamerBereich;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.method.HandlerMethod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static de.bochmann.haushaltsbuch.shared.openapi.Schemas.eigenschaften;
import static de.bochmann.haushaltsbuch.shared.openapi.Schemas.objekt;
import static de.bochmann.haushaltsbuch.shared.openapi.Schemas.typ;

/**
 * Fehlerantworten ({@code ProblemDetail} mit {@code code}): Je Fehlerstatus listet jede Operation alle möglichen
 * Codes, in der Beschreibung und als {@code enum} von {@code code}. Die allgemeinen leitet {@link #ergaenzen} aus
 * Pfad, Methode, Anfrage und Anmeldung ab, eigene des Endpunkts kommen aus {@link Fehlerantwort}. Was die Codes
 * bedeuten, steht in {@code docs/api.md} und {@code docs/api/<modul>.md}.
 */
final class Fehlerantworten {

	static final String PROBLEM = "Problem";

	private static final String FELDFEHLER = "Feldfehler";

	/**
	 * Codes aus {@link Fehlerantwort} je Status, nur zwischen {@link #merken} und {@link #ergaenzen};
	 * steht nicht in der fertigen Beschreibung.
	 */
	private static final String FEHLERANTWORTEN = "x-fehlerantworten";

	private Fehlerantworten() {
	}

	/**
	 * Merkt sich die {@link Fehlerantwort}en der Controller-Methode an der Operation; nur hier ist die Methode
	 * bekannt (als {@code OperationCustomizer}). Zusammengeführt mit den allgemeinen Fehlern wird später in
	 * {@link #ergaenzen}.
	 */
	static Operation merken(Operation operation, HandlerMethod handlerMethod) {
		Map<String, List<String>> codes = new TreeMap<>();
		AnnotatedElementUtils.findMergedRepeatableAnnotations(handlerMethod.getMethod(), Fehlerantwort.class)
				.forEach(antwort -> codes.computeIfAbsent(String.valueOf(antwort.status().value()),
						status -> new ArrayList<>()).add(antwort.code()));
		if (!codes.isEmpty()) {
			operation.addExtension(FEHLERANTWORTEN, codes);
		}
		return operation;
	}

	/** Schemas {@code Problem} und {@code Feldfehler}, auf die jede Fehlerantwort verweist. */
	static void schemas(Components components) {
		components.addSchemas(FELDFEHLER, objekt(eigenschaften(
				"feld", typ("string", "null").description("Pfad des Feldes wie in der Anfrage, z. B. passwort, preis.wert oder preise[2].gueltigAb; leer bei Regeln ohne Feld."),
				"code", typ("string").description("Name der Regel, z. B. NotNull, Size, Unbekannt."),
				"parameter", typ("object").additionalProperties(true).description("Werte für den Text, z. B. gesetzte Attribute der Regel wie {\"min\": 8}; bei Feldregeln dieselben wie in x-regeln.")))
				.required(List.of("code", "parameter")));
		components.addSchemas(PROBLEM, objekt(eigenschaften(
				"type", typ("string"),
				"title", typ("string"),
				"status", typ("integer"),
				"detail", typ("string").description("Englisch, nur für Entwickler und Logs."),
				"instance", typ("string"),
				"code", typ("string").description("Stabiler Fehlercode, z. B. VALIDIERUNG oder NICHT_ANGEMELDET; die möglichen "
						+ "Werte stehen je Antwort als enum. Bedeutung: docs/api.md, Abschnitt Fehlerantworten, "
						+ "und docs/api/<modul>.md."),
				Probleme.TRACE_ID, typ("string").description("Trace-ID der Anfrage (W3C Trace Context, 32 Hex-Zeichen), "
						+ "dieselbe wie im Log; fehlt, wenn das Tracing aus ist."),
				"felder", typ("array").items(new Schema<>().$ref(FELDFEHLER))
						.description("Nur bei VALIDIERUNG: je Verstoß ein Eintrag.")))
				.required(List.of("status", "code")));
	}

	/** Je Status alle möglichen Codes der Operation: die allgemeinen abgeleitet, dazu die aus {@link Fehlerantwort}. */
	@SuppressWarnings("unchecked")
	static void ergaenzen(String pfad, PathItem.HttpMethod methode, Operation operation, Components components) {
		Map<Integer, Set<String>> codes = new TreeMap<>();
		if (operation.getRequestBody() != null) {
			code(codes, HttpStatus.BAD_REQUEST, Probleme.VALIDIERUNG, Probleme.ANFRAGE_UNGUELTIG);
		}
		if (operation.getParameters() != null && !operation.getParameters().isEmpty()) {
			// Pfad-ID kein UUID, Pflichtparameter fehlt, Wert passt nicht zum Typ.
			code(codes, HttpStatus.BAD_REQUEST, Probleme.ANFRAGE_UNGUELTIG);
		}
		if (!Anmeldebeschreibung.oeffentlich(operation)) {
			code(codes, HttpStatus.UNAUTHORIZED, Probleme.NICHT_ANGEMELDET);
		}
		if (Stream.concat(Arrays.stream(Komponente.values()).map(Komponente::apiPfad),
				Arrays.stream(GemeinsamerBereich.values()).map(GemeinsamerBereich::apiPfad))
				.anyMatch(apiPfad -> pfad.startsWith(apiPfad + "/") || pfad.equals(apiPfad))) {
			code(codes, HttpStatus.FORBIDDEN, Probleme.KEIN_ZUGRIFF);
		}
		if (Anmeldebeschreibung.schreibend(methode)) {
			code(codes, HttpStatus.FORBIDDEN, Probleme.CSRF_TOKEN_UNGUELTIG);
		}
		if (pfad.contains("{")) {
			code(codes, HttpStatus.NOT_FOUND, Probleme.NICHT_GEFUNDEN);
		}
		if (versioniert(operation, components)) {
			code(codes, HttpStatus.CONFLICT, Probleme.KONFLIKT);
		}
		code(codes, HttpStatus.INTERNAL_SERVER_ERROR, Probleme.INTERNER_FEHLER);
		if (operation.getExtensions() != null
				&& operation.getExtensions().remove(FEHLERANTWORTEN) instanceof Map<?, ?> eigene) {
			((Map<String, List<String>>) eigene).forEach((status, liste) ->
					codes.computeIfAbsent(Integer.valueOf(status), s -> new TreeSet<>()).addAll(liste));
			if (operation.getExtensions().isEmpty()) {
				operation.setExtensions(null);
			}
		}

		ApiResponses antworten = operation.getResponses();
		codes.forEach((status, liste) -> antworten.addApiResponse(String.valueOf(status), fehler(status, liste)));
	}

	private static void code(Map<Integer, Set<String>> codes, HttpStatus status, String... neue) {
		codes.computeIfAbsent(status.value(), s -> new TreeSet<>()).addAll(List.of(neue));
	}

	/**
	 * Mit Versionsprüfung (409 {@code KONFLIKT}): {@code version} im Request-Body ({@code PUT}, Aktionen wie die
	 * Wiederaufnahme) oder als Parameter ({@code DELETE}).
	 */
	private static boolean versioniert(Operation operation, Components components) {
		if (operation.getParameters() != null
				&& operation.getParameters().stream().anyMatch(parameter -> "version".equals(parameter.getName()))) {
			return true;
		}
		if (operation.getRequestBody() == null || operation.getRequestBody().getContent() == null) {
			return false;
		}
		return operation.getRequestBody().getContent().values().stream().anyMatch(inhalt -> {
			Schema<?> schema = Schemas.aufgeloest(inhalt.getSchema(), components);
			return schema != null && schema.getProperties() != null && schema.getProperties().containsKey("version");
		});
	}

	/**
	 * {@code Problem} mit den möglichen Codes als {@code enum}, damit die SPA mit erzeugten Typen gezielt prüfen
	 * kann; die Beschreibung nennt sie ebenfalls.
	 */
	private static ApiResponse fehler(int status, Set<String> codes) {
		Schema<Object> code = typ("string");
		code.setEnum(new ArrayList<>(codes));
		Schema<Object> schema = new Schema<>();
		schema.setAllOf(List.of(new Schema<>().$ref(PROBLEM), objekt(eigenschaften("code", code))));
		return new ApiResponse()
				.description(HttpStatus.valueOf(status).getReasonPhrase() + ": " + String.join(", ", codes) + ".")
				.content(new Content().addMediaType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE,
						new MediaType().schema(schema)));
	}

}
