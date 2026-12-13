/**
 * Modul Nutzer: Registrierung, Profil und Kontolöschung. Die Konten in Keycloak legt es über
 * {@code anmeldung.Identitaetsanbieter} an und löscht sie darüber. Die gebuchten Komponenten gehören dem Haushalt
 * (Modul {@code haushalt}). Für die Anmeldung beantwortet das Modul {@code anmeldung.NutzerAbfrage}: Angemeldet wird
 * nur, wer hier registriert ist.
 */
@ApplicationModule(displayName = "Nutzer")
package de.bochmann.haushaltsbuch.nutzer;

import org.springframework.modulith.ApplicationModule;
