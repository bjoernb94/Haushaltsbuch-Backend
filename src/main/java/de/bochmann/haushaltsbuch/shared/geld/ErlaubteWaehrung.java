package de.bochmann.haushaltsbuch.shared.geld;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Arrays;
import java.util.Currency;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Nur Währungen, die die Anwendung schon unterstützt; vorerst nur EUR (weitere mit Issue #30).
 * In Fehlerantworten erscheint der Name als {@code code} in {@code felder}, die erlaubten Währungen als
 * {@code parameter} {@code waehrungen}; dieselben stehen in der OpenAPI ({@code x-regeln}). Deshalb sind sie ein
 * Attribut, gedacht ist es für alle Beträge gleich.
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ErlaubteWaehrung.Pruefung.class)
@interface ErlaubteWaehrung {

	String message() default "Währung wird nicht unterstützt";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	/** ISO-Codes der erlaubten Währungen. */
	String[] waehrungen() default {"EUR"};

	class Pruefung implements ConstraintValidator<ErlaubteWaehrung, Currency> {

		private Set<Currency> erlaubt;

		@Override
		public void initialize(ErlaubteWaehrung regel) {
			erlaubt = Arrays.stream(regel.waehrungen()).map(Currency::getInstance).collect(Collectors.toUnmodifiableSet());
		}

		@Override
		public boolean isValid(Currency waehrung, ConstraintValidatorContext context) {
			return waehrung == null || erlaubt.contains(waehrung);
		}

	}

}
