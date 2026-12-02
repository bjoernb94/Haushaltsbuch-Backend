package de.bochmann.haushaltsbuch.shared.eingabe;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Text, den {@link Textbereinigung} unverändert lässt, z.&nbsp;B. ein Passwort. Leer wird hier nicht zu {@code null},
 * Pflichtfelder brauchen deshalb {@code @NotEmpty} statt {@code @NotNull}.
 */
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface Unbereinigt {
}
