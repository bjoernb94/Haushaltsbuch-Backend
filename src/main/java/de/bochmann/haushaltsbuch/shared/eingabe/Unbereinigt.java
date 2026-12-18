package de.bochmann.haushaltsbuch.shared.eingabe;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Text, den {@link Textbereinigung} unverändert lässt, z.&nbsp;B. ein Passwort. Leer wird hier nicht zu {@code null},
 * Pflichtfelder brauchen deshalb {@code @NotEmpty} statt {@code @NotNull}. Auch an einer Feldregel für Strings, die keine
 * Texte sind, z.&nbsp;B. {@code shared.zeit.Datum}; dann gilt es für jedes Feld mit dieser Regel, auch über eine
 * zusammengesetzte wie {@code PlausiblesDatum}.
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Unbereinigt {
}
