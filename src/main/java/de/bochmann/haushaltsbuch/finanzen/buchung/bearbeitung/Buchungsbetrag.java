package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahl;
import de.bochmann.haushaltsbuch.shared.dezimal.OhneVorzeichen;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Der Betrag einer Buchung beim Erfassen und Ändern (BE-4): ein Dezimal-String ({@link Dezimalzahl}) ohne Vorzeichen
 * ({@link OhneVorzeichen}), größer 0 ({@code Positive}), mit höchstens {@link Geld#VORKOMMASTELLEN} Vor- und
 * {@link Geld#NACHKOMMASTELLEN} Nachkommastellen ({@code Digits}). Die Stellen der Währung prüft der
 * {@link BuchungService}, weil sie am Konto steht.
 * <p>
 * Eine zusammengesetzte Regel ohne {@code @ReportAsSingleViolation}: Feldfehler und OpenAPI zeigen die einzelnen
 * Regeln, nie {@code Buchungsbetrag}.
 */
@Dezimalzahl
@OhneVorzeichen
@Positive
@Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@interface Buchungsbetrag {

	String message() default "";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
