package de.bochmann.haushaltsbuch.finanzen.bankkonto.bearbeitung;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahl;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Zinssatz eines Bankkontos in Prozent pro Jahr ({@code zinssatz}): ein Dezimal-String von 0 bis 100 mit höchstens
 * zwei Nachkommastellen. Zusammengesetzt wie {@code shared.geld.Preisbetrag}: Feldfehler und OpenAPI zeigen
 * {@code Dezimalzahl}, {@code DecimalMin}, {@code DecimalMax} und {@code Digits}.
 */
@Dezimalzahl
@DecimalMin("0")
@DecimalMax("100")
@Digits(integer = 3, fraction = 2)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface Zinssatz {

	String message() default "";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
