/**
 * Modul Nutzer: Registrierung, Profil und Konto in Keycloak. Die gebuchten Komponenten gehören
 * dem Haushalt (Modul {@code haushalt}). Für die Anmeldung beantwortet das Modul
 * {@code shared.security.NutzerAbfrage}: Angemeldet wird nur, wer hier registriert ist.
 */
@ApplicationModule(displayName = "Nutzer")
package de.bochmann.haushaltsbuch.nutzer;

import org.springframework.modulith.ApplicationModule;
