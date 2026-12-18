package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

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
 * Prozent einer regelmäßigen Preissteigerung ({@code preissteigerung.prozent}): ein Dezimal-String größer 0, höchstens
 * 100, höchstens zwei Nachkommastellen. Zusammengesetzt wie {@code Preisbetrag}: Feldfehler und OpenAPI zeigen
 * {@code Dezimalzahl}, {@code DecimalMin}, {@code DecimalMax} und {@code Digits}.
 */
@Dezimalzahl
@DecimalMin(value = "0", inclusive = false)
@DecimalMax("100")
@Digits(integer = 3, fraction = 2)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface Steigerungsprozent {

	String message() default "";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
