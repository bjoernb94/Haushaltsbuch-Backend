/**
 * Modul Nutzer: Registrierung, Profil und Kontolöschung. Die Konten in Keycloak legt es über
 * {@code anmeldung.Identitaetsanbieter} an und löscht sie darüber. Die gebuchten Komponenten gehören dem Haushalt
 * (Modul {@code haushalt}). Für die Anmeldung beantwortet das Modul {@code anmeldung.NutzerAbfrage}: Angemeldet wird
 * nur, wer hier registriert ist.
 * <p>
 * Themen: {@code registrierung} (Registrierung, Passwortrichtlinie) und {@code konto} (Nutzer-Entity, Profil mit
 * Sprache und Format, Kontolöschung). Das Modul bietet anderen Modulen keine eigenen Typen an; das Wurzelpaket ist leer.
 */
@ApplicationModule(displayName = "Nutzer")
package de.bochmann.haushaltsbuch.nutzer;

import org.springframework.modulith.ApplicationModule;
