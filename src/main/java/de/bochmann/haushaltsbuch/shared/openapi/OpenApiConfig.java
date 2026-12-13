package de.bochmann.haushaltsbuch.shared.openapi;

import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Ergänzt die von springdoc erzeugte OpenAPI-Beschreibung um das, was sich nicht aus den Controllern ablesen lässt.
 * Eingecheckt als {@code docs/openapi.json} (siehe {@code OpenApiExportTests}). Je Aufgabe eine Klasse:
 * <ul>
 *   <li>{@link Anmeldebeschreibung}: Session-Cookie und CSRF-Header, Restzeit der Sitzung, Abmeldung.</li>
 *   <li>{@link Fehlerantworten}: je Status alle möglichen Codes, allgemeine abgeleitet, eigene aus
 *   {@link Fehlerantwort}.</li>
 *   <li>{@link Schemaregeln}: in Erfolgsantworten jedes Feld Pflicht, {@code x-bereinigt} nur in Anfragen.</li>
 *   <li>{@link Regelbeschreibung}: die Feldregeln jedes Felds ({@code x-regeln}, eigene Bean).</li>
 * </ul>
 * Damit sich aus der Datei Typen erzeugen lassen, beschreibt springdoc Felder mit {@code @Nullable} als nullable
 * ({@code application.yml}) und Enums als eigene Schemas.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	private static final String DOKU = "https://github.com/bjoernb94/Haushaltsbuch-Backend/blob/main/docs/api.md";

	static {
		// Eigene Schemas statt inline, damit die SPA benannte Typen bekommt; zentral, damit die Enums frei von Swagger bleiben.
		ModelResolver.enumsAsRef = true;
	}

	/**
	 * Ein Customizer statt je Aufgabe einer, damit die Reihenfolge feststeht: Die Sitzungs-Header kommen auch an die
	 * Fehlerantworten, also danach; die Abmeldung muss vor der Schleife über die Pfade stehen.
	 */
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
			Anmeldebeschreibung.beschreiben(openApi);
			Fehlerantworten.schemas(openApi.getComponents());
			Schemaregeln.antwortfelderPflicht(openApi);
			Schemaregeln.bereinigtNurInAnfragen(openApi);
			openApi.getPaths().forEach((pfad, eintrag) -> eintrag.readOperationsMap().forEach((methode, operation) -> {
				Fehlerantworten.ergaenzen(pfad, methode, operation, openApi.getComponents());
				Anmeldebeschreibung.sicherheit(methode, operation);
				Anmeldebeschreibung.sitzungsHeader(pfad, operation);
			}));
		};
	}

	/** Siehe {@link Fehlerantworten#merken}. */
	@Bean
	OperationCustomizer fehlerantworten() {
		return Fehlerantworten::merken;
	}

}
