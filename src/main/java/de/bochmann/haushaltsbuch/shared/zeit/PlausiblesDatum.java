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
 * Fachliches Datum in einer Anfrage zwischen {@link #VON} und {@link #BIS}, z.&nbsp;B. Vertragsbeginn oder
 * Buchungsdatum: ein String in der Form von {@link Datum} (ADR 0038), das diese Regel enthält. Ohne die Grenze
 * ergäben Werte wie {@code 9999-12-31} beim Weiterzählen einen Überlauf oder ließen sich nicht sinnvoll speichern.
 * Einen String, der kein {@link Datum} ist, prüft die Grenze nicht, er bekommt nur diesen Feldfehler; leere Werte
 * prüft {@code @NotNull}.
 * <p>
 * In Fehlerantworten erscheint der Name als {@code code} in {@code felder}, die Grenzen als {@code parameter}
 * {@code von} und {@code bis}; dieselben stehen in der OpenAPI ({@code x-regeln}). Deshalb sind sie Attribute, gedacht
 * sind sie für alle Felder gleich. Feldfehler und {@code x-regeln} zeigen {@code PlausiblesDatum} und {@code Datum}
 * einzeln.
 */
@Datum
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

	class Pruefung implements ConstraintValidator<PlausiblesDatum, String> {

		private LocalDate von;

		private LocalDate bis;

		@Override
		public void initialize(PlausiblesDatum regel) {
			von = LocalDate.parse(regel.von());
			bis = LocalDate.parse(regel.bis());
		}

		@Override
		public boolean isValid(String text, ConstraintValidatorContext context) {
			if (text == null || !Datumswerte.gueltig(text)) {
				return true;
			}
			LocalDate datum = Datumswerte.wert(text);
			return !datum.isBefore(von) && !datum.isAfter(bis);
		}

	}

}
