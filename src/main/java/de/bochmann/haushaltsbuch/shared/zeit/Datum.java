package de.bochmann.haushaltsbuch.shared.zeit;

import de.bochmann.haushaltsbuch.shared.eingabe.Unbereinigt;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ein Datum in einer Anfrage als String in der Form {@code JJJJ-MM-TT} ({@link Datumswerte#MUSTER}), den es im
 * Kalender gibt (ADR 0038). Das Feld ist deshalb ein {@code String}; den Wert liefert {@link Datumswerte#wert}. Steckt
 * in {@link PlausiblesDatum}, dessen Grenzen einen ungültigen String nicht prüfen, damit er nur diesen Feldfehler
 * bekommt.
 * <p>
 * Ein Datum ist kein Text: {@link Unbereinigt}, Leerraum und ein leerer String sind ein Verstoß, nicht
 * {@code null}. In Fehlerantworten erscheint der Name als {@code code} in {@code felder}, das Muster als
 * {@code parameter} {@code muster}; dasselbe steht in der OpenAPI ({@code x-regeln} und {@code pattern}). Deshalb ist
 * es ein Attribut; es muss mit {@link Datumswerte#MUSTER} übereinstimmen (Test).
 */
@Unbereinigt
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE,
		ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Datum.Pruefung.class)
public @interface Datum {

	String message() default "Kein Datum in der Form JJJJ-MM-TT";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	/** Wie {@link Datumswerte#MUSTER}, als regulärer Ausdruck für die SPA. */
	String muster() default "^[0-9]{4}-[0-9]{2}-[0-9]{2}$";

	class Pruefung implements ConstraintValidator<Datum, String> {

		@Override
		public boolean isValid(String wert, ConstraintValidatorContext context) {
			// Fehlt er, meldet das @NotNull.
			return wert == null || Datumswerte.gueltig(wert);
		}

	}

}
