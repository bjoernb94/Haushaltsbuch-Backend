package de.bochmann.haushaltsbuch.shared.fachdaten;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Klasse, die mit {@link HaushaltKontext#fuer} den Haushalt wechseln darf, z.&nbsp;B. ein Job ohne Request oder ein
 * Service, an den er delegiert. Listener brauchen das nicht: Sie laufen synchron im Request (ADR 0028).
 * <p>
 * Ruft eine Klasse ohne diese Annotation {@code fuer} auf, scheitert {@code HaushaltstrennungArchitekturTests}
 * ({@code docs/entwicklung.md} „Trennung der Haushalte“). Gilt auch für Lambdas und innere Klassen der Klasse.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface WechseltHaushalt {

	/** Warum die Klasse den Haushalt wechselt; nicht leer. */
	String value();

}
