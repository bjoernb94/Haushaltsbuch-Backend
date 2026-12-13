package de.bochmann.haushaltsbuch.shared.openapi;

import org.springframework.http.HttpStatus;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Fehler, den ein Endpunkt außer den allgemeinen liefern kann, für die OpenAPI-Beschreibung. Die allgemeinen
 * Fehler (Validierung, Anmeldung, CSRF, ID, Version, interner Fehler) ergänzt {@link Fehlerantworten} selbst; mit
 * dieser Annotation kommen die dazu, die erst ein {@code @ExceptionHandler} oder ein Service zur Laufzeit
 * erzeugt, z.&nbsp;B. {@code 409 EMAIL_BEREITS_VERGEBEN} bei der Registrierung.
 * <p>
 * {@code code} ist eine Konstante, die auch der Handler verwendet, damit beide nicht auseinanderlaufen. Die
 * Annotation behauptet nur, dass der Code vorkommen kann; dass der Handler ihn liefert, prüfen die Tests des
 * Controllers. Jeder Code muss in {@code docs/api.md} oder {@code docs/api/<modul>.md} stehen
 * ({@code OpenApiExportTests}).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Repeatable(Fehlerantwort.Liste.class)
public @interface Fehlerantwort {

	HttpStatus status();

	String code();

	/** Sammelt wiederholte {@link Fehlerantwort}en; nicht direkt verwenden. */
	@Documented
	@Retention(RetentionPolicy.RUNTIME)
	@Target(ElementType.METHOD)
	public @interface Liste {

		Fehlerantwort[] value();

	}

}
