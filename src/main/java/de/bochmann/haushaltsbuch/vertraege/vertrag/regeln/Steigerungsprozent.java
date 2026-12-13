package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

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
 * Prozent einer regelmäßigen Preissteigerung ({@code preissteigerung.prozent}): größer 0, höchstens 100, höchstens
 * zwei Nachkommastellen. Zusammengesetzt wie {@code Preisbetrag}: Feldfehler und OpenAPI zeigen {@code DecimalMin},
 * {@code DecimalMax} und {@code Digits}.
 */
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
