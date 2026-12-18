package de.bochmann.haushaltsbuch.shared.openapi;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahl;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.eingabe.Unbereinigt;
import de.bochmann.haushaltsbuch.shared.fehler.Regelparameter;
import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.zeit.Datum;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.metadata.ConstraintDescriptor;
import jakarta.validation.metadata.PropertyDescriptor;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Beschreibt die Feldregeln (Bean Validation) jedes Felds in der OpenAPI, damit die SPA sie vorab prüfen kann
 * (ADR 0025). Zusätzlich zu den Standardangaben, die springdoc selbst setzt ({@code maxLength}, {@code minimum} …):
 * <ul>
 *   <li>{@value #REGELN}: alle Regeln des Felds als {@code code} und {@code parameter}, genau wie sie im Feldfehler
 *   stünden ({@link Regelparameter}), auch die, die JSON Schema nicht ausdrücken kann ({@code PlausiblesDatum},
 *   {@code ErlaubteWaehrung}, {@code Digits} …). Regeln an Listeneinträgen stehen an {@code items}.</li>
 *   <li>{@value #BEREINIGT}: Texte, die das Backend vor der Prüfung bereinigt ({@code Textbereinigung}), also jedes
 *   {@code String}-Feld ohne {@link Unbereinigt}, bei Listen von Texten an {@code items}, auch
 *   {@code waehrung} (in der OpenAPI das Schema {@code Waehrung}, in Java ein {@code String}), nicht Strings mit
 *   einer Feldregel, die {@link Unbereinigt} trägt ({@link Datum}, {@link Dezimalzahl}): Sie sind kein Text. Nur in
 *   Anfragen sinnvoll; aus Schemas, die nur in Antworten vorkommen, entfernt es {@link Schemaregeln}.</li>
 *   <li>{@value #UNBEREINIGT}: Texte mit {@link Unbereinigt}, die das Backend so prüft, wie sie ankommen.</li>
 * </ul>
 * Außerdem ergänzt und korrigiert sie Standardangaben, die springdoc falsch oder gar nicht setzt:
 * <ul>
 *   <li>{@code minItems}/{@code minLength}: springdoc übernimmt das {@code min = 0} von {@code @Size(max = …)}, auch
 *   neben {@code @NotEmpty} (dort gilt 1). Eine 0 sagt nichts und entfällt.</li>
 *   <li>{@code pattern} bei {@code @Email(regexp = …)}: springdoc setzt nur {@code format: email}.</li>
 *   <li>Ein {@code String} mit {@link ErlaubteWaehrung} verweist auf das Schema {@link Waehrung}, siehe dort.</li>
 *   <li>Dezimalwerte sind Dezimal-Strings (ADR 0037): ein {@code BigDecimal} (Antworten) als {@code type: string} mit
 *   {@code pattern}, ein {@code String} mit {@link Dezimalzahl} (Anfragen) mit demselben {@code pattern} und ohne
 *   {@code minimum}/{@code maximum}.</li>
 *   <li>Datumswerte in Anfragen sind ein {@code String} mit {@link Datum} (ADR 0038): {@code format: date} wie bei
 *   {@code LocalDate} und das Muster als {@code pattern}.</li>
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
		Class<?> klasse = Json.mapper().constructType(typ.getType()).getRawClass();
		if (klasse == BigDecimal.class) {
			return new StringSchema().pattern(Dezimalzahlen.MUSTER);
		}
		Schema<?> schema = kette.next().resolve(typ, context, kette);
		if (schema != null && klasse.getName().startsWith(EIGENE) && !klasse.isEnum()) {
			Schema<?> modell = schema.get$ref() != null && schema.get$ref().startsWith(SCHEMAS)
					? context.getDefinedModels().get(schema.get$ref().substring(SCHEMAS.length()))
					: schema;
			if (modell != null && modell.getProperties() != null) {
				beschreiben(klasse, modell.getProperties(), context);
			}
		}
		return schema;
	}

	private void beschreiben(Class<?> klasse, Map<String, Schema> felder, ModelConverterContext context) {
		for (PropertyDescriptor eigenschaft : validator.getConstraintsForClass(klasse).getConstrainedProperties()) {
			Schema<?> feld = felder.get(eigenschaft.getPropertyName());
			if (feld == null) {
				continue;
			}
			var constraints = Regelparameter.einzelregeln(eigenschaft.getConstraintDescriptors());
			regeln(feld, constraints);
			mindestlaenge(feld, constraints);
			muster(feld, constraints);
			eigenschaft.getConstrainedContainerElementTypes().forEach(eintrag -> {
				if (feld.getItems() != null) {
					regeln(feld.getItems(), Regelparameter.einzelregeln(eintrag.getConstraintDescriptors()));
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
			else if (feld.getType() == String.class
					&& !MergedAnnotations.from(feld).isPresent(Unbereinigt.class)) {
				schema.addExtension(BEREINIGT, true);
				if (feld.isAnnotationPresent(ErlaubteWaehrung.class)) {
					alsWaehrung(schema, context);
				}
			}
			else if (Collection.class.isAssignableFrom(feld.getType()) && schema.getItems() != null
					&& feld.getGenericType() instanceof ParameterizedType liste
					&& liste.getActualTypeArguments()[0] == String.class) {
				schema.getItems().addExtension(BEREINIGT, true);
			}
		}
	}

	/**
	 * In Java ein {@code String}, damit eine unbekannte Währung ein Feldfehler wird ({@link ErlaubteWaehrung}); in der
	 * OpenAPI das Schema {@link Waehrung} wie in Antworten, damit die SPA einen Typ und die Liste daraus bekommt.
	 */
	private static void alsWaehrung(Schema<?> feld, ModelConverterContext context) {
		context.resolve(new AnnotatedType(Waehrung.class));
		feld.setType(null);
		feld.setTypes(null);
		feld.set$ref(SCHEMAS + Waehrung.class.getSimpleName());
	}

	private static void mindestlaenge(Schema<?> feld, List<ConstraintDescriptor<?>> constraints) {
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

	private static void muster(Schema<?> feld, List<ConstraintDescriptor<?>> constraints) {
		constraints.stream()
				.map(ConstraintDescriptor::getAnnotation)
				.filter(Email.class::isInstance)
				.map(email -> ((Email) email).regexp())
				.filter(regexp -> !".*".equals(regexp))
				.findFirst()
				.ifPresent(feld::setPattern);
		constraints.stream()
				.map(ConstraintDescriptor::getAnnotation)
				.filter(Dezimalzahl.class::isInstance)
				.findFirst()
				.ifPresent(dezimalzahl -> alsDezimalzahl(feld, ((Dezimalzahl) dezimalzahl).muster()));
		constraints.stream()
				.map(ConstraintDescriptor::getAnnotation)
				.filter(Datum.class::isInstance)
				.findFirst()
				.ifPresent(datum -> {
					feld.setFormat("date");
					feld.setPattern(((Datum) datum).muster());
				});
	}

	/**
	 * Ein Dezimal-String ({@link Dezimalzahl}): Grenzen aus {@code DecimalMin}, {@code DecimalMax} und
	 * {@code Positive} setzt springdoc als {@code minimum}/{@code maximum}, die JSON Schema nur auf Zahlen anwendet; sie
	 * entfallen, die SPA findet sie in {@value #REGELN}.
	 */
	private static void alsDezimalzahl(Schema<?> feld, String muster) {
		feld.setPattern(muster);
		feld.setMinimum(null);
		feld.setMaximum(null);
		feld.setExclusiveMinimum(null);
		feld.setExclusiveMaximum(null);
		feld.setExclusiveMinimumValue(null);
		feld.setExclusiveMaximumValue(null);
	}

	/** Sortiert, damit die eingecheckte Datei nicht von der Reihenfolge der Metadaten abhängt. */
	private static void regeln(Schema<?> schema, List<ConstraintDescriptor<?>> constraints) {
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
