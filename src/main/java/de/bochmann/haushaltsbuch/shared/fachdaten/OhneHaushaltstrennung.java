package de.bochmann.haushaltsbuch.shared.fachdaten;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Entity mit Spalte {@code haushalt_id}, die bewusst nicht von {@link FachEntity} erbt und deshalb nicht
 * automatisch nach Haushalten getrennt wird, z.&nbsp;B. weil die Tabelle auch Zeilen ohne Haushalt enthält. Ihre
 * Abfragen schränken {@code haushalt_id} selbst ein, mit {@link HaushaltKontext#id()}.
 * <p>
 * Ohne diese Annotation lässt eine solche Entity {@code HaushaltstrennungArchitekturTests} scheitern
 * ({@code docs/entwicklung.md} „Trennung der Haushalte“).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OhneHaushaltstrennung {

	/** Warum die Entity keine {@link FachEntity} ist und wo sie selbst filtert; nicht leer. */
	String value();

}
