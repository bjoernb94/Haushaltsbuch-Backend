package de.bochmann.haushaltsbuch.shared.openapi;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Ergänzt die von springdoc erzeugte OpenAPI-Beschreibung um das, was sich nicht aus den Controllern
 * ablesen lässt: Anmeldung per Session-Cookie und CSRF-Header, die allgemeinen Fehlerantworten
 * ({@code ProblemDetail} mit {@code code}), die Header mit der Restzeit der Sitzung und die Abmeldung, die die
 * Security-Filterkette bereitstellt. Eingecheckt als {@code docs/openapi.json} (siehe {@code OpenApiExportTests}).
 * <p>
 * Damit sich aus der Datei Typen erzeugen lassen: Felder mit {@code @Nullable} beschreibt springdoc als
 * nullable ({@code application.yml}), Enums als eigene Schemas, und in Antworten ist jedes Feld Pflicht.
 * <p>
 * Die Feldregeln jeder Anfrage beschreibt {@link Regelbeschreibung} ({@code x-regeln}, {@code x-bereinigt} nur in
 * Anfragen, siehe {@link #bereinigtNurInAnfragen}). Je Fehlerstatus listet jede
 * Operation alle möglichen Codes, in der Beschreibung und als {@code enum} von {@code code}: die allgemeinen leitet
 * {@link #ergaenzen} aus Pfad, Methode, Anfrage und Anmeldung ab, eigene des Endpunkts kommen aus
 * {@link Fehlerantwort}. Was die Codes bedeuten, steht in {@code docs/api.md} und {@code docs/api/<modul>.md}.
 * Öffentliche Endpunkte markiert der Controller mit {@code @SecurityRequirements} ohne Inhalt.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	static final String SESSION = "session";

	static final String CSRF = "csrf";

	static final String PROBLEM = "Problem";

	private static final String FELDFEHLER = "Feldfehler";

	/** Header mit der Restzeit der Sitzung, siehe {@code SitzungRestzeitFilter}. */
	static final String SITZUNG_REST = "Sitzung-Rest";

	static final String SITZUNG_MAX_REST = "Sitzung-Max-Rest";

	/**
	 * Codes aus {@link Fehlerantwort} je Status, nur zwischen {@link #fehlerantworten()} und {@link #ergaenzen};
	 * steht nicht in der fertigen Beschreibung.
	 */
	private static final String FEHLERANTWORTEN = "x-fehlerantworten";

	private static final String DOKU = "https://github.com/bjoernb94/Haushaltsbuch-Backend/blob/main/docs/api.md";

	static {
		// Jackson schreibt Currency als ISO-Code ("EUR"), nicht als Objekt (Betrag.waehrung).
		SpringDocUtils.getConfig().replaceWithClass(Currency.class, String.class);
		// Eigene Schemas statt inline, damit die SPA benannte Typen bekommt; zentral, damit die Enums frei von Swagger bleiben.
		ModelResolver.enumsAsRef = true;
	}

	@Bean
	OpenApiCustomizer haushaltsbuchApi() {
		return openApi -> {
			openApi.info(new Info()
					.title("Haushaltsbuch-Backend")
					// Version des API-Vertrags, nicht des Builds; Änderungen zeigt der Diff von docs/openapi.json.
					.version("1")
					.description("API für die SPA. Anmeldung, Fehlercodes und Datenformate: " + DOKU));
			// Relativ statt der URL der Anfrage, damit die eingecheckte Datei nicht vom Testlauf abhängt.
			openApi.servers(List.of(new Server().url("/")));
			if (openApi.getComponents() == null) {
				openApi.setComponents(new Components());
			}
			komponenten(openApi.getComponents());
			abmeldung(openApi);
			antwortfelderPflicht(openApi);
			bereinigtNurInAnfragen(openApi);
			openApi.getPaths().forEach((pfad, eintrag) -> eintrag.readOperationsMap()
					.forEach((methode, operation) -> ergaenzen(pfad, methode, operation, openApi.getComponents())));
		};
	}

	/**
	 * Merkt sich die {@link Fehlerantwort}en der Controller-Methode an der Operation; nur hier ist die Methode
	 * bekannt. Zusammengeführt mit den allgemeinen Fehlern wird später in {@link #ergaenzen}.
	 */
	@Bean
	OperationCustomizer fehlerantworten() {
		return (operation, handlerMethod) -> {
			Map<String, List<String>> codes = new TreeMap<>();
			AnnotatedElementUtils.findMergedRepeatableAnnotations(handlerMethod.getMethod(), Fehlerantwort.class)
					.forEach(antwort -> codes.computeIfAbsent(String.valueOf(antwort.status().value()),
							status -> new ArrayList<>()).add(antwort.code()));
			if (!codes.isEmpty()) {
				operation.addExtension(FEHLERANTWORTEN, codes);
			}
			return operation;
		};
	}

	private static void komponenten(Components components) {
		components.addSecuritySchemes(SESSION, new SecurityScheme()
				.type(SecurityScheme.Type.APIKEY)
				.in(SecurityScheme.In.COOKIE)
				.name("JSESSIONID")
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
				"felder", typ("array").items(new Schema<>().$ref(FELDFEHLER))
						.description("Nur bei VALIDIERUNG: je Verstoß ein Eintrag.")))
				.required(List.of("status", "code")));
	}

	/**
	 * {@code POST /api/abmeldung} stellt die Security-Filterkette bereit, nicht ein Controller. Der
	 * Logout-Filter läuft vor der Zugriffsprüfung: Ohne Anmeldung kommt ebenfalls 204, daher wie ein
	 * öffentlicher Endpunkt beschrieben (nur CSRF-Token).
	 */
	private static void abmeldung(OpenAPI openApi) {
		openApi.getPaths().addPathItem("/api/abmeldung", new PathItem().post(new Operation()
				.tags(List.of("Anmeldung"))
				.operationId("abmelden")
				.summary("Beendet die Session im Backend und die Sitzung bei Keycloak; ohne Anmeldung ebenfalls 204.")
				.security(List.of())
				.responses(new ApiResponses().addApiResponse("204", new ApiResponse().description("No Content")))));
	}

	/**
	 * Das Backend liefert immer alle Felder, auch die mit {@code null}. Daher ist in Erfolgsantworten jedes
	 * Feld Pflicht, sonst würde die SPA neben {@code null} auch noch „fehlt“ behandeln müssen. Vor
	 * {@link #ergaenzen} und nur bei 2xx, denn bei {@code Problem} dürfen Felder wirklich fehlen.
	 */
	private static void antwortfelderPflicht(OpenAPI openApi) {
		Set<Schema> gesehen = new HashSet<>();
		openApi.getPaths().values().forEach(eintrag -> eintrag.readOperations().forEach(operation ->
				operation.getResponses().forEach((status, antwort) -> {
					if (status.startsWith("2") && antwort.getContent() != null) {
						antwort.getContent().values().forEach(inhalt ->
								allePflicht(inhalt.getSchema(), openApi.getComponents(), gesehen));
					}
				})));
	}

	private static void allePflicht(Schema<?> schema, Components components, Set<Schema> gesehen) {
		if (schema == null) {
			return;
		}
		if (schema.get$ref() != null) {
			String name = schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1);
			allePflicht(components.getSchemas().get(name), components, gesehen);
			return;
		}
		if (!gesehen.add(schema)) {
			return;
		}
		allePflicht(schema.getItems(), components, gesehen);
		if (schema.getOneOf() != null) {
			schema.getOneOf().forEach(variante -> allePflicht(variante, components, gesehen));
		}
		if (schema.getProperties() != null) {
			schema.setRequired(schema.getProperties().keySet().stream().sorted().toList());
			schema.getProperties().values().forEach(feld -> allePflicht(feld, components, gesehen));
		}
	}

	/**
	 * {@link Regelbeschreibung} kennt nur die Klasse, nicht ob sie gelesen oder geschrieben wird, und kennzeichnet daher
	 * jeden Text als bereinigt. Das gilt aber nur für Anfragen: Aus Schemas, die von keinem Request-Body aus erreichbar
	 * sind, fällt {@value Regelbeschreibung#BEREINIGT} wieder weg.
	 */
	private static void bereinigtNurInAnfragen(OpenAPI openApi) {
		Components components = openApi.getComponents();
		if (components.getSchemas() == null) {
			return;
		}
		Set<String> anfragen = new HashSet<>();
		openApi.getPaths().values().forEach(eintrag -> eintrag.readOperations().forEach(operation -> {
			if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null) {
				operation.getRequestBody().getContent().values()
						.forEach(inhalt -> erreichbar(inhalt.getSchema(), components, anfragen));
			}
		}));
		components.getSchemas().forEach((name, schema) -> {
			Map<String, Schema> felder = schema.getProperties();
			if (!anfragen.contains(name) && felder != null) {
				felder.values().forEach(feld -> {
					ohneBereinigt(feld);
					ohneBereinigt(feld.getItems());
				});
			}
		});
	}

	/** Namen aller Schemas, die von {@code schema} aus über {@code $ref} erreichbar sind. */
	private static void erreichbar(Schema<?> schema, Components components, Set<String> namen) {
		if (schema == null) {
			return;
		}
		if (schema.get$ref() != null) {
			String name = schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1);
			if (namen.add(name)) {
				erreichbar(components.getSchemas().get(name), components, namen);
			}
			return;
		}
		erreichbar(schema.getItems(), components, namen);
		for (List<Schema> varianten : Arrays.asList(schema.getOneOf(), schema.getAnyOf(), schema.getAllOf())) {
			if (varianten != null) {
				varianten.forEach(variante -> erreichbar(variante, components, namen));
			}
		}
		if (schema.getProperties() != null) {
			schema.getProperties().values().forEach(feld -> erreichbar(feld, components, namen));
		}
	}

	private static void ohneBereinigt(Schema<?> schema) {
		if (schema != null && schema.getExtensions() != null) {
			schema.getExtensions().remove(Regelbeschreibung.BEREINIGT);
			if (schema.getExtensions().isEmpty()) {
				schema.setExtensions(null);
			}
		}
	}

	/**
	 * Anmeldung und Fehlerantworten je Operation: je Status alle möglichen Codes, die allgemeinen abgeleitet, dazu
	 * die aus {@link Fehlerantwort}. Fehlerantworten beschreibt nur diese Methode.
	 */
	@SuppressWarnings("unchecked")
	private static void ergaenzen(String pfad, PathItem.HttpMethod methode, Operation operation, Components components) {
		boolean oeffentlich = operation.getSecurity() != null && operation.getSecurity().isEmpty();
		boolean schreibend = methode != PathItem.HttpMethod.GET && methode != PathItem.HttpMethod.HEAD
				&& methode != PathItem.HttpMethod.OPTIONS;

		var anmeldung = new SecurityRequirement();
		if (!oeffentlich) {
			anmeldung.addList(SESSION);
		}
		if (schreibend) {
			anmeldung.addList(CSRF);
		}
		operation.setSecurity(anmeldung.isEmpty() ? List.of() : List.of(anmeldung));

		Map<Integer, Set<String>> codes = new TreeMap<>();
		if (operation.getRequestBody() != null) {
			code(codes, HttpStatus.BAD_REQUEST, Probleme.VALIDIERUNG, Probleme.ANFRAGE_UNGUELTIG);
		}
		if (operation.getParameters() != null && !operation.getParameters().isEmpty()) {
			// Pfad-ID kein UUID, Pflichtparameter fehlt, Wert passt nicht zum Typ.
			code(codes, HttpStatus.BAD_REQUEST, Probleme.ANFRAGE_UNGUELTIG);
		}
		if (!oeffentlich) {
			code(codes, HttpStatus.UNAUTHORIZED, Probleme.NICHT_ANGEMELDET);
		}
		if (Arrays.stream(Komponente.values()).anyMatch(komponente -> pfad.startsWith(komponente.apiPfad() + "/")
				|| pfad.equals(komponente.apiPfad()))) {
			code(codes, HttpStatus.FORBIDDEN, Probleme.KEIN_ZUGRIFF);
		}
		if (schreibend) {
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
		if (pfad.startsWith("/api/") && !pfad.equals("/api/abmeldung")) {
			// Auch Fehlerantworten, solange die Session danach noch besteht; nach der Abmeldung und bei 401 gibt es keine.
			antworten.forEach((status, antwort) -> {
				if (!status.equals("401")) {
					antwort
							.addHeaderObject(SITZUNG_REST, new Header().$ref(SITZUNG_REST))
							.addHeaderObject(SITZUNG_MAX_REST, new Header().$ref(SITZUNG_MAX_REST));
				}
			});
		}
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
			Schema<?> schema = inhalt.getSchema();
			if (schema != null && schema.get$ref() != null) {
				schema = components.getSchemas().get(schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1));
			}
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

	private static Map<String, Schema> eigenschaften(Object... nameUndSchema) {
		Map<String, Schema> eigenschaften = new TreeMap<>();
		for (int i = 0; i < nameUndSchema.length; i += 2) {
			eigenschaften.put((String) nameUndSchema[i], (Schema<?>) nameUndSchema[i + 1]);
		}
		return eigenschaften;
	}

	private static Schema<Object> objekt(Map<String, Schema> eigenschaften) {
		return typ("object").properties(eigenschaften);
	}

	/** OpenAPI 3.1: Typen als Liste, z.&nbsp;B. {@code ["string", "null"]} für optionale Werte. */
	private static Schema<Object> typ(String... typen) {
		var schema = new Schema<Object>();
		for (String typ : typen) {
			schema.addType(typ);
		}
		return schema;
	}

}
