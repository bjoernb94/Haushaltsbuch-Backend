package de.bochmann.haushaltsbuch.shared.security;

import io.swagger.v3.oas.annotations.Parameter;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Setzt einen Controller-Parameter vom Typ {@link java.util.UUID} auf die ID des angemeldeten Nutzers
 * ({@link AngemeldeterNutzer#id}). Ohne gültiges {@code sub} im Token antwortet die Anfrage mit 401
 * {@code NICHT_ANGEMELDET}, bevor der Controller läuft ({@link NutzerIdResolver}). In der OpenAPI-Beschreibung
 * erscheint der Parameter nicht.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Parameter(hidden = true)
public @interface NutzerId {
}
