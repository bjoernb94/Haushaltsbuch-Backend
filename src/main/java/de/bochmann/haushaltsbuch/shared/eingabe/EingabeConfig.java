package de.bochmann.haushaltsbuch.shared.eingabe;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.type.LogicalType;

/** Wie der {@code JsonMapper} von Spring Boot Request-Bodys liest; Texte bereinigt {@link Textbereinigung}. */
@Configuration(proxyBeanMethods = false)
class EingabeConfig {

	/**
	 * Liest Request-Bodys streng: Jeder Wert muss den JSON-Typ seines Felds haben, sonst ist die Anfrage unlesbar
	 * ({@code ANFRAGE_UNGUELTIG}, {@code docs/api.md} „Was die API annimmt“). Jackson wandelt sonst still um, und ein
	 * Fehler im Client käme als anderer Wert in die Datenbank. Abgelehnt werden:
	 * <ul>
	 *   <li>unbekannte Felder (ein Tippfehler in einem optionalen Feld ginge sonst verloren),</li>
	 *   <li>Strings für Zahlen und Wahrheitswerte ({@code "1"}, {@code "true"}) und Zahlen für Wahrheitswerte
	 *   ({@code 1}),</li>
	 *   <li>Kommazahlen für Ganzzahlen ({@code 1.0}),</li>
	 *   <li>Zahlen für Enums ({@code 0} statt des Namens),</li>
	 *   <li>ein leerer String für alles, was kein Text ist (Zahl, Wahrheitswert, Enum, Liste, Objekt); bei Texten macht
	 *   {@link Textbereinigung} {@code null} daraus,</li>
	 *   <li>ein einzelner Wert statt einer Liste und {@code null} für primitive Felder.</li>
	 * </ul>
	 * Unbekannte Enum-Werte und Enums in anderer Schreibweise lehnt Jackson ohnehin ab. Zahlen und Wahrheitswerte in
	 * Textfeldern lehnt {@link Textbereinigung} ab, Datumswerte und Dezimalwerte sind Strings mit eigener Feldregel
	 * (ADR 0037, 0038).
	 */
	@Bean
	JsonMapperBuilderCustomizer strengesLesen() {
		return builder -> builder.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
				.enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
				.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
				.disable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
				.disable(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
				.disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
				.enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
				.withCoercionConfigDefaults(regel -> regel
						.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)
						.setAcceptBlankAsEmpty(false))
				.withCoercionConfig(LogicalType.Boolean, regel -> regel
						.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
						.setCoercion(CoercionInputShape.String, CoercionAction.Fail))
				.withCoercionConfig(LogicalType.Integer, regel -> regel
						.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
						.setCoercion(CoercionInputShape.String, CoercionAction.Fail))
				.withCoercionConfig(LogicalType.Float, regel -> regel
						.setCoercion(CoercionInputShape.String, CoercionAction.Fail));
	}

}
