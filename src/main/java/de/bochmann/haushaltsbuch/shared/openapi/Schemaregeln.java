package de.bochmann.haushaltsbuch.shared.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Regeln für die Schemas, die springdoc nicht kennt, weil sie davon abhängen, ob ein Schema gelesen oder geschrieben
 * wird: In Erfolgsantworten ist jedes Feld Pflicht ({@link #antwortfelderPflicht}), und {@code x-bereinigt} gilt nur
 * für Anfragen ({@link #bereinigtNurInAnfragen}).
 */
final class Schemaregeln {

	private Schemaregeln() {
	}

	/**
	 * Das Backend liefert immer alle Felder, auch die mit {@code null}. Daher ist in Erfolgsantworten jedes
	 * Feld Pflicht, sonst würde die SPA neben {@code null} auch noch „fehlt“ behandeln müssen. Nur bei 2xx, denn bei
	 * {@code Problem} dürfen Felder wirklich fehlen.
	 */
	static void antwortfelderPflicht(OpenAPI openApi) {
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
			allePflicht(Schemas.aufgeloest(schema, components), components, gesehen);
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
	static void bereinigtNurInAnfragen(OpenAPI openApi) {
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
			if (namen.add(Schemas.name(schema.get$ref()))) {
				erreichbar(Schemas.aufgeloest(schema, components), components, namen);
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

}
