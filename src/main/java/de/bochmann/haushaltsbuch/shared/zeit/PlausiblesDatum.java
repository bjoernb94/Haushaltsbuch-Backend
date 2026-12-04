package de.bochmann.haushaltsbuch.shared.zeit;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;

/**
 * Fachliches Datum zwischen {@link #VON} und {@link #BIS}, z.&nbsp;B. Vertragsbeginn oder Buchungsdatum. Ohne die
 * Grenze ergäben Werte wie {@code +999999999-12-31} beim Weiterzählen einen Überlauf oder ließen sich in Postgres
 * nicht speichern (500 statt 400). Leere Werte prüft {@code @NotNull}. In Fehlerantworten erscheint der Name als
 * {@code code} in {@code felder}, die Grenzen als {@code parameter} {@code von} und {@code bis}; dieselben stehen in
 * der OpenAPI ({@code x-regeln}). Deshalb sind sie Attribute, gedacht sind sie für alle Felder gleich.
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PlausiblesDatum.Pruefung.class)
public @interface PlausiblesDatum {

	String VON = "1900-01-01";

	String BIS = "2199-12-31";

	String message() default "Datum muss zwischen {von} und {bis} liegen";

	/** Frühestes erlaubtes Datum, ISO-8601. */
	String von() default VON;

	/** Spätestes erlaubtes Datum, ISO-8601. */
	String bis() default BIS;

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Pruefung implements ConstraintValidator<PlausiblesDatum, LocalDate> {

		private LocalDate von;

		private LocalDate bis;

		@Override
		public void initialize(PlausiblesDatum regel) {
			von = LocalDate.parse(regel.von());
			bis = LocalDate.parse(regel.bis());
		}

		@Override
		public boolean isValid(LocalDate datum, ConstraintValidatorContext context) {
			return datum == null || (!datum.isBefore(von) && !datum.isAfter(bis));
		}

	}

}
