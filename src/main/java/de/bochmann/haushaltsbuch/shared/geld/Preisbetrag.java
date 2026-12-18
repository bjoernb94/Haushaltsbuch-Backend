package de.bochmann.haushaltsbuch.shared.geld;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahl;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Betrag größer 0 in einer Anfrage, z.&nbsp;B. ein Preis oder einmalige Kosten: ein Dezimal-String
 * ({@link Dezimalzahl}), {@code Positive} und höchstens {@link Geld#VORKOMMASTELLEN} Vor- und
 * {@link Geld#NACHKOMMASTELLEN} Nachkommastellen ({@code Digits}). Die Stellen der Währung prüft die Aggregatregel des
 * Objekts ({@link Nachkommastellen}), leere Werte {@code @NotNull}.
 * <p>
 * Eine zusammengesetzte Regel ohne {@code @ReportAsSingleViolation}: Feldfehler und OpenAPI ({@code x-regeln}) zeigen
 * die einzelnen Regeln {@code Dezimalzahl}, {@code Positive} und {@code Digits}, nie {@code Preisbetrag} (siehe
 * {@code docs/entwicklung.md} „Feldregeln an einer Stelle“).
 */
@Dezimalzahl
@Positive
@Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
public @interface Preisbetrag {

	String message() default "";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
