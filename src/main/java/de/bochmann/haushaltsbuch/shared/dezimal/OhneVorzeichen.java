package de.bochmann.haushaltsbuch.shared.dezimal;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ein Dezimalwert ohne Vorzeichen, z.&nbsp;B. der Betrag einer Buchung, deren Richtung ein eigenes Feld bestimmt (BE-4):
 * {@code "-12.00"} ist ein Verstoß. Ein {@code +} ist schon keine {@link Dezimalzahl}. Eine Zahl, die kein gültiger
 * Dezimalwert ist, prüft die Regel nicht, sie bekommt nur den Feldfehler {@code Dezimalzahl}; leere Werte prüft
 * {@code @NotNull}.
 * <p>
 * Daneben meldet meist auch {@code Positive} den Wert; die SPA zeigt dann den Text dieser Regel, der sagt, was zu tun
 * ist.
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE,
		ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = OhneVorzeichen.Pruefung.class)
public @interface OhneVorzeichen {

	String message() default "Bitte ohne Vorzeichen";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Pruefung implements ConstraintValidator<OhneVorzeichen, String> {

		@Override
		public boolean isValid(String wert, ConstraintValidatorContext context) {
			return wert == null || !Dezimalzahlen.gueltig(wert) || !wert.startsWith("-");
		}

	}

}
