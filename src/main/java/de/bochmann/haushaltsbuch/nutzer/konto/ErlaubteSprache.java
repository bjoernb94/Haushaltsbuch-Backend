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
 * Nur Sprachen, die die Anwendung unterstützt ({@link Sprache}), für das Feld {@code sprache} in Anfragen; Muster wie
 * {@code shared.geld.ErlaubteWaehrung}. Die erlaubten Tags erscheinen als {@code parameter} {@code sprachen} im
 * Feldfehler und in der OpenAPI ({@code x-regeln}); sie müssen mit {@link Sprache} übereinstimmen (Test).
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ErlaubteSprache.Pruefung.class)
public @interface ErlaubteSprache {

	String message() default "Sprache wird nicht unterstützt";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	/** BCP-47-Tags der erlaubten Sprachen, wie {@link Sprache}. */
	String[] sprachen() default {"de", "en"};

	class Pruefung implements ConstraintValidator<ErlaubteSprache, String> {

		private Set<String> erlaubt;

		@Override
		public void initialize(ErlaubteSprache regel) {
			erlaubt = Set.of(regel.sprachen());
		}

		@Override
		public boolean isValid(String sprache, ConstraintValidatorContext context) {
			// Fehlt sie, meldet das @NotNull.
			return sprache == null || erlaubt.contains(sprache);
		}

	}

}
