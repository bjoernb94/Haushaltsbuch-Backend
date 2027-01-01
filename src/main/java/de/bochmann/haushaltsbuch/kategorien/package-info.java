/**
 * Modul Kategorien: der Kategorienkatalog eines Haushalts, den Verträge und Buchungen nutzen (ADR 0057). Ein eigenes
 * Modul, weil Vertragsübersicht und Finanzübersicht einzeln gebucht werden; erreichbar mit einer der beiden
 * ({@code shared.GemeinsamerBereich}).
 * <p>
 * Öffentliche API: {@link de.bochmann.haushaltsbuch.kategorien.Kategorien} (Angaben zu Kategorien lesen, eine
 * Kategorie zum Zuordnen prüfen und sperren) mit {@link de.bochmann.haushaltsbuch.kategorien.Kategorieangaben} und den
 * Enums {@link de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel},
 * {@link de.bochmann.haushaltsbuch.kategorien.Kategorieart} und
 * {@link de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe}, dazu die Schnittstelle
 * {@link de.bochmann.haushaltsbuch.kategorien.Kategorienutzung}, über die jedes Modul meldet, wie oft es welche
 * Kategorie nutzt. Andere Module speichern nur die ID einer Kategorie, ohne Fremdschlüssel (ADR 0005), und hängen von
 * diesem Modul ab, nicht umgekehrt.
 */
@ApplicationModule(displayName = "Kategorien")
package de.bochmann.haushaltsbuch.kategorien;

import org.springframework.modulith.ApplicationModule;
