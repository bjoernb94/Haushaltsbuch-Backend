package de.bochmann.haushaltsbuch.finanzen.bankkonto.iban;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Eine gültige IBAN ({@link Ibans#gueltig}), Leerzeichen und Kleinbuchstaben erlaubt. Ob sie zur Bank passt und im
 * Haushalt noch frei ist, prüft der Service. In Fehlerantworten erscheint der Name als {@code code} in {@code felder}.
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Iban.Pruefung.class)
public @interface Iban {

	String message() default "Keine gültige IBAN";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Pruefung implements ConstraintValidator<Iban, String> {

		@Override
		public boolean isValid(String iban, ConstraintValidatorContext context) {
			// Fehlt sie, meldet das @NotNull.
			return iban == null || Ibans.gueltig(Ibans.bereinigt(iban));
		}

	}

}
