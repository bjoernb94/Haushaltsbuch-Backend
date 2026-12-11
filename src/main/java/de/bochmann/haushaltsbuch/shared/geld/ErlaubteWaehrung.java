package de.bochmann.haushaltsbuch.shared.geld;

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
 * Nur Währungen, die die Anwendung unterstützt ({@link Waehrung}). Für das
 * Feld {@code waehrung} in Anfragen, das deshalb ein {@code String} ist: Als Enum scheiterte ein unbekannter Wert schon
 * beim Lesen des JSON ({@code ANFRAGE_UNGUELTIG}) statt als Feldfehler. Das Feld bekommt in der OpenAPI trotzdem das
 * Schema {@code Waehrung} ({@code @Schema(implementation = Waehrung.class)}).
 * <p>
 * In Fehlerantworten erscheint der Name als {@code code} in {@code felder}, die erlaubten Währungen als
 * {@code parameter} {@code waehrungen}; dieselben stehen in der OpenAPI ({@code x-regeln}). Deshalb sind sie ein
 * Attribut; es muss mit {@link Waehrung} übereinstimmen (Test).
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ErlaubteWaehrung.Pruefung.class)
public @interface ErlaubteWaehrung {

	String message() default "Währung wird nicht unterstützt";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	/** ISO-Codes der erlaubten Währungen, wie {@link Waehrung}. */
	String[] waehrungen() default {"EUR", "USD", "GBP", "CHF", "DKK", "SEK", "NOK", "PLN", "CZK", "HUF", "RON", "ISK",
			"TRY"};

	class Pruefung implements ConstraintValidator<ErlaubteWaehrung, String> {

		private Set<String> erlaubt;

		@Override
		public void initialize(ErlaubteWaehrung regel) {
			erlaubt = Set.of(regel.waehrungen());
		}

		@Override
		public boolean isValid(String waehrung, ConstraintValidatorContext context) {
			// Fehlt sie, meldet das @NotNull.
			return waehrung == null || erlaubt.contains(waehrung);
		}

	}

}
