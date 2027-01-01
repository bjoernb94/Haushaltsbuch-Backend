/**
 * Gemeinsames Modul mit den Querschnittstypen aller Module: Basis der Fach-Entities mit Trennung der Haushalte
 * ({@code fachdaten}), Fehlerbehandlung ({@code fehler}), Dezimalwerte in der API ({@code dezimal}), Geldbeträge
 * ({@code geld}), Wechselkurse der EZB ({@code wechselkurse}), Zeit ({@code zeit}), Bereinigung der Eingaben
 * ({@code eingabe}), Mailversand ({@code mail}), Datenexport
 * ({@code export}), API-Beschreibung ({@code openapi}), der angemeldete Nutzer ({@code security}) und
 * {@link de.bochmann.haushaltsbuch.shared.Komponente} mit
 * {@link de.bochmann.haushaltsbuch.shared.GemeinsamerBereich}.
 * <p>
 * Andere Module dürfen das Wurzelpaket und die Unterpakete mit {@code @NamedInterface} nutzen; alles andere
 * (z.&nbsp;B. {@code systemstatus}) ist intern. Neue Unterpakete sind damit intern, bis sie ausdrücklich zur API
 * gehören. Anmeldung, Sitzung und Keycloak liegen im Modul {@code anmeldung}.
 */
@ApplicationModule(displayName = "Shared")
package de.bochmann.haushaltsbuch.shared;

import org.springframework.modulith.ApplicationModule;
