package de.bochmann.haushaltsbuch.shared.openapi;

import de.bochmann.haushaltsbuch.shared.eingabe.Unbereinigt;
import de.bochmann.haushaltsbuch.shared.fehler.Regelparameter;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.Schema;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.metadata.ConstraintDescriptor;
import jakarta.validation.metadata.PropertyDescriptor;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Beschreibt die Feldregeln (Bean Validation) jedes Felds in der OpenAPI, damit die SPA sie vorab prüfen kann
 * (ADR 0025). Zusätzlich zu den Standardangaben, die springdoc selbst setzt ({@code maxLength}, {@code minimum} …):
 * <ul>
 *   <li>{@value #REGELN}: alle Regeln des Felds als {@code code} und {@code parameter}, genau wie sie im Feldfehler
 *   stünden ({@link Regelparameter}), auch die, die JSON Schema nicht ausdrücken kann ({@code PlausiblesDatum},
 *   {@code PositiverBetrag}, {@code Digits} …). Regeln an Listeneinträgen stehen an {@code items}.</li>
 *   <li>{@value #BEREINIGT}: Texte, die das Backend vor der Prüfung bereinigt ({@code Textbereinigung}), also jedes
 *   {@code String}-Feld ohne {@link Unbereinigt}, bei Listen von Texten an {@code items}. Nicht etwa
 *   {@code Betrag.waehrung}: In der OpenAPI auch ein {@code string}, in Java aber eine {@code Currency}. Nur in Anfragen
 *   sinnvoll; aus Schemas, die nur in Antworten vorkommen, entfernt es {@code OpenApiConfig}.</li>
 *   <li>{@value #UNBEREINIGT}: Texte mit {@link Unbereinigt}, die das Backend so prüft, wie sie ankommen.</li>
 * </ul>
 * Außerdem ergänzt und korrigiert sie Standardangaben, die springdoc falsch oder gar nicht setzt:
 * <ul>
 *   <li>{@code minItems}/{@code minLength}: springdoc übernimmt das {@code min = 0} von {@code @Size(max = …)}, auch
 *   neben {@code @NotEmpty} (dort gilt 1). Eine 0 sagt nichts und entfällt.</li>
 *   <li>{@code pattern} bei {@code @Email(regexp = …)}: springdoc setzt nur {@code format: email}.</li>
 * </ul>
 */
@Component
class Regelbeschreibung implements ModelConverter {

	static final String REGELN = "x-regeln";

	static final String BEREINIGT = "x-bereinigt";

	static final String UNBEREINIGT = "x-unbereinigt";

	private static final String EIGENE = "de.bochmann.haushaltsbuch.";

	private static final String SCHEMAS = "#/components/schemas/";

	private final Validator validator;

	Regelbeschreibung(Validator validator) {
		this.validator = validator;
	}

	@Override
	public Schema<?> resolve(AnnotatedType typ, ModelConverterContext context, Iterator<ModelConverter> kette) {
		if (!kette.hasNext()) {
			return null;
		}
		Schema<?> schema = kette.next().resolve(typ, context, kette);
		Class<?> klasse = Json.mapper().constructType(typ.getType()).getRawClass();
		if (schema != null && klasse.getName().startsWith(EIGENE) && !klasse.isEnum()) {
			Schema<?> modell = schema.get$ref() != null && schema.get$ref().startsWith(SCHEMAS)
					? context.getDefinedModels().get(schema.get$ref().substring(SCHEMAS.length()))
					: schema;
			if (modell != null && modell.getProperties() != null) {
				beschreiben(klasse, modell.getProperties());
			}
		}
		return schema;
	}

	private void beschreiben(Class<?> klasse, Map<String, Schema> felder) {
		for (PropertyDescriptor eigenschaft : validator.getConstraintsForClass(klasse).getConstrainedProperties()) {
			Schema<?> feld = felder.get(eigenschaft.getPropertyName());
			if (feld == null) {
				continue;
			}
			regeln(feld, eigenschaft.getConstraintDescriptors());
			mindestlaenge(feld, eigenschaft.getConstraintDescriptors());
			muster(feld, eigenschaft.getConstraintDescriptors());
			eigenschaft.getConstrainedContainerElementTypes().forEach(eintrag -> {
				if (feld.getItems() != null) {
					regeln(feld.getItems(), eintrag.getConstraintDescriptors());
				}
			});
		}
		for (Field feld : klasse.getDeclaredFields()) {
			Schema<?> schema = felder.get(feld.getName());
			if (schema == null || Modifier.isStatic(feld.getModifiers())) {
				continue;
			}
			if (feld.isAnnotationPresent(Unbereinigt.class)) {
				schema.addExtension(UNBEREINIGT, true);
			}
			else if (feld.getType() == String.class) {
				schema.addExtension(BEREINIGT, true);
			}
			else if (Collection.class.isAssignableFrom(feld.getType()) && schema.getItems() != null
					&& feld.getGenericType() instanceof ParameterizedType liste
					&& liste.getActualTypeArguments()[0] == String.class) {
				schema.getItems().addExtension(BEREINIGT, true);
			}
		}
	}

	private static void mindestlaenge(Schema<?> feld, Set<ConstraintDescriptor<?>> constraints) {
		if (constraints.stream().anyMatch(constraint -> constraint.getAnnotation() instanceof NotEmpty)) {
			if (feld.getMinItems() != null && feld.getMinItems() < 1) {
				feld.setMinItems(1);
			}
			if (feld.getMinLength() != null && feld.getMinLength() < 1) {
				feld.setMinLength(1);
			}
		}
		if (feld.getMinItems() != null && feld.getMinItems() == 0) {
			feld.setMinItems(null);
		}
		if (feld.getMinLength() != null && feld.getMinLength() == 0) {
			feld.setMinLength(null);
		}
	}

	private static void muster(Schema<?> feld, Set<ConstraintDescriptor<?>> constraints) {
		constraints.stream()
				.map(ConstraintDescriptor::getAnnotation)
				.filter(Email.class::isInstance)
				.map(email -> ((Email) email).regexp())
				.filter(regexp -> !".*".equals(regexp))
				.findFirst()
				.ifPresent(feld::setPattern);
	}

	/** Sortiert, damit die eingecheckte Datei nicht von der Reihenfolge der Metadaten abhängt. */
	private static void regeln(Schema<?> schema, Set<ConstraintDescriptor<?>> constraints) {
		if (constraints.isEmpty()) {
			return;
		}
		List<Map<String, Object>> regeln = constraints.stream()
				.map(constraint -> {
					Map<String, Object> regel = new LinkedHashMap<>();
					regel.put("code", Regelparameter.code(constraint));
					regel.put("parameter", Regelparameter.parameter(constraint));
					return regel;
				})
				.distinct()
				.sorted(Comparator.comparing(regel -> regel.get("code") + regel.get("parameter").toString()))
				.toList();
		schema.addExtension(REGELN, regeln);
	}

}
