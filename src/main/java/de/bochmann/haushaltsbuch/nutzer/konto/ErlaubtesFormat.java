package de.bochmann.haushaltsbuch.nutzer.konto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Set;

/**
 * Nur Formate, die die Anwendung unterstützt ({@link Format}), für das Feld {@code format} in Anfragen; wie
 * {@link ErlaubteSprache}. Die erlaubten Tags erscheinen als {@code parameter} {@code formate}; sie müssen mit
 * {@link Format} übereinstimmen (Test).
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ErlaubtesFormat.Pruefung.class)
public @interface ErlaubtesFormat {

	String message() default "Format wird nicht unterstützt";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	/** BCP-47-Tags der erlaubten Formate, wie {@link Format}. */
	String[] formate() default {"de-DE", "en-GB", "en-US"};

	class Pruefung implements ConstraintValidator<ErlaubtesFormat, String> {

		private Set<String> erlaubt;

		@Override
		public void initialize(ErlaubtesFormat regel) {
			erlaubt = Set.of(regel.formate());
		}

		@Override
		public boolean isValid(String format, ConstraintValidatorContext context) {
			// Fehlt es, meldet das @NotNull.
			return format == null || erlaubt.contains(format);
		}

	}

}
