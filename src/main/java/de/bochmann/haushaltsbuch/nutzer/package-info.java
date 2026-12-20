/**
 * Modul Nutzer: Registrierung, Profil, Datenexport und Kontolöschung. Die Konten in Keycloak legt es über
 * {@code anmeldung.Identitaetsanbieter} an und löscht sie darüber. Die gebuchten Komponenten gehören dem Haushalt
 * (Modul {@code haushalt}). Für die Anmeldung beantwortet das Modul {@code anmeldung.NutzerAbfrage}: Angemeldet wird
 * nur, wer hier registriert ist.
 * <p>
 * Themen: {@code registrierung} (Registrierung, Passwortrichtlinie), {@code konto} (Nutzer-Entity, Profil mit
 * Sprache und Format, Kontolöschung) und {@code export} (Datenexport per Mail im Hintergrund; die Dateien liefern die
 * Module über {@code shared.export.Exportquelle}). Das Modul bietet anderen Modulen keine eigenen Typen an; das Wurzelpaket ist leer.
 */
@ApplicationModule(displayName = "Nutzer")
package de.bochmann.haushaltsbuch.nutzer;

import org.springframework.modulith.ApplicationModule;
