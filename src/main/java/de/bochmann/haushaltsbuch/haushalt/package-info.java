/**
 * Modul Haushalt: Besitzer der Fachdaten, seine Mitglieder, Währung und gebuchten Komponenten. Der Nutzer richtet
 * seinen Haushalt nach der Registrierung selbst ein ({@code POST /api/haushalt}, Schritt 2).
 * <p>
 * Öffentliche API: {@link de.bochmann.haushaltsbuch.haushalt.HaushaltService} zum Anlegen, für die Komponenten und zum
 * Entfernen eines Mitglieds, mit {@link de.bochmann.haushaltsbuch.haushalt.KeinHaushaltException}; die Ereignisse
 * {@link de.bochmann.haushaltsbuch.haushalt.HaushaltAngelegt}, auf das die Fachmodule einrichten, was jeder Haushalt
 * von Anfang an hat, und {@link de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht}, auf das die Fachmodule die Daten des Haushalts
 * löschen, und {@link de.bochmann.haushaltsbuch.haushalt.MitgliedEntfernt}, auf das sie die Daten eines entfernten
 * Mitglieds löschen, wenn der Haushalt bleibt. Den Haushalt des angemeldeten Nutzers liefert das Modul über {@code shared.fachdaten.HaushaltAbfrage} an
 * den {@code HaushaltKontext}, dafür hängen Fachmodule nicht von diesem Modul ab, und seine Komponenten über
 * {@code anmeldung.KomponentenAbfrage} an die Security-Konfiguration; je Anfrage nur einmal gelesen.
 */
@ApplicationModule(displayName = "Haushalt")
package de.bochmann.haushaltsbuch.haushalt;

import org.springframework.modulith.ApplicationModule;
