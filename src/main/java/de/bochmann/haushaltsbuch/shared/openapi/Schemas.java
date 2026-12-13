package de.bochmann.haushaltsbuch.shared.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.Schema;

import java.util.Map;
import java.util.TreeMap;

/** Bausteine für Schemas, gemeinsam für {@link Anmeldebeschreibung}, {@link Fehlerantworten} und {@link Schemaregeln}. */
final class Schemas {

	private Schemas() {
	}

	/** Eigenschaften eines Objekts aus abwechselnd Name und Schema, sortiert nach Name. */
	static Map<String, Schema> eigenschaften(Object... nameUndSchema) {
		Map<String, Schema> eigenschaften = new TreeMap<>();
		for (int i = 0; i < nameUndSchema.length; i += 2) {
			eigenschaften.put((String) nameUndSchema[i], (Schema<?>) nameUndSchema[i + 1]);
		}
		return eigenschaften;
	}

	static Schema<Object> objekt(Map<String, Schema> eigenschaften) {
		return typ("object").properties(eigenschaften);
	}

	/** OpenAPI 3.1: Typen als Liste, z.&nbsp;B. {@code ["string", "null"]} für optionale Werte. */
	static Schema<Object> typ(String... typen) {
		var schema = new Schema<Object>();
		for (String typ : typen) {
			schema.addType(typ);
		}
		return schema;
	}

	/** Name des Schemas, auf das {@code $ref} zeigt, z.&nbsp;B. {@code Problem} aus {@code #/components/schemas/Problem}. */
	static String name(String ref) {
		return ref.substring(ref.lastIndexOf('/') + 1);
	}

	/** Das Schema selbst oder, bei {@code $ref}, das benannte Schema aus {@code components}. */
	static Schema<?> aufgeloest(Schema<?> schema, Components components) {
		return schema != null && schema.get$ref() != null ? components.getSchemas().get(name(schema.get$ref())) : schema;
	}

}
