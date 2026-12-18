package de.bochmann.haushaltsbuch.shared.dezimal;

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
 * Ein Dezimalwert in einer Anfrage als Dezimal-String in kanonischer Form (ADR 0037): Punkt als Dezimaltrenner, keine
 * Tausendertrennzeichen, kein Exponent, optional {@code -} ({@link Dezimalzahlen#MUSTER}). Das Feld ist deshalb ein
 * {@code String}; den Wert liefert {@link Dezimalzahlen#wert}. Steckt in den zusammengesetzten Regeln wie
 * {@code shared.geld.Preisbetrag}, die übrigen Regeln ({@code Digits}, {@code Positive} …) prüfen einen ungültigen String nicht
 * ({@link Dezimalzahlen}), damit er nur diesen Feldfehler bekommt.
 * <p>
 * Ein Dezimalwert ist kein Text (ADR 0038): {@link Unbereinigt}, Leerraum und ein leerer String sind ein Verstoß,
 * nicht {@code null}.
 * <p>
 * In Fehlerantworten erscheint der Name als {@code code} in {@code felder}, das Muster als {@code parameter}
 * {@code muster}; dasselbe steht in der OpenAPI ({@code x-regeln} und {@code pattern}). Deshalb ist es ein Attribut;
 * es muss mit {@link Dezimalzahlen#MUSTER} übereinstimmen (Test).
 */
@Unbereinigt
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE,
		ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Dezimalzahl.Pruefung.class)
public @interface Dezimalzahl {

	String message() default "Keine Dezimalzahl in kanonischer Form";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	/** Wie {@link Dezimalzahlen#MUSTER}, als regulärer Ausdruck für die SPA. */
	String muster() default "^-?[0-9]+(\\.[0-9]+)?$";

	class Pruefung implements ConstraintValidator<Dezimalzahl, String> {

		@Override
		public boolean isValid(String wert, ConstraintValidatorContext context) {
			// Fehlt er, meldet das @NotNull.
			return wert == null || Dezimalzahlen.gueltig(wert);
		}

	}

}
