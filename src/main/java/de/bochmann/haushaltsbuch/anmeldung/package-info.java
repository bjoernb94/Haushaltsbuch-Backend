/**
 * Modul Anmeldung: Anmeldung mit Session im Backend, Sitzung und Security-Konfiguration sowie alle Zugriffe auf
 * Keycloak (Token-Endpunkt, Admin API, Health-Indikator).
 * <p>
 * Öffentliche API: {@link de.bochmann.haushaltsbuch.anmeldung.Anmeldung} (anmelden, Passwort prüfen, Session beenden)
 * und {@link de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter} (Konten anlegen, lesen und
 * löschen, Passwortrichtlinie) mit ihren Exceptions, darunter
 * {@link de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException} (503). Die Daten dafür liefern andere
 * Module über {@link de.bochmann.haushaltsbuch.anmeldung.NutzerAbfrage} ({@code nutzer}) und
 * {@link de.bochmann.haushaltsbuch.anmeldung.KomponentenAbfrage} ({@code haushalt}), sodass dieses Modul von keinem
 * anderen Modul außer {@code shared} abhängt.
 * <p>
 * Intern: {@code sitzung} (Session, Filter, {@code SecurityConfig}, Endpunkte für Anmeldung und Sitzung) und
 * {@code keycloak} (Adapter für Keycloak).
 */
@ApplicationModule(displayName = "Anmeldung")
package de.bochmann.haushaltsbuch.anmeldung;

import org.springframework.modulith.ApplicationModule;
