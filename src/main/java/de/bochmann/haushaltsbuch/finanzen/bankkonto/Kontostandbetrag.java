package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahl;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Digits;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ein eingegebener Kontostand, beim Erfassen der ersten Buchung (BE-6) wie beim Korrigieren (KB-7): ein Dezimal-String
 * ({@link Dezimalzahl}), auch negativ, mit höchstens {@link Geld#VORKOMMASTELLEN} Vor- und {@link Geld#NACHKOMMASTELLEN}
 * Nachkommastellen ({@code Digits}). Die Stellen der Währung prüft der Service, ob er Pflicht ist, ebenfalls.
 * <p>
 * Eine zusammengesetzte Regel ohne {@code @ReportAsSingleViolation}: Feldfehler und OpenAPI zeigen {@code Dezimalzahl}
 * und {@code Digits}, nie {@code Kontostandbetrag}.
 */
@Dezimalzahl
@Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface Kontostandbetrag {

	String message() default "";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
