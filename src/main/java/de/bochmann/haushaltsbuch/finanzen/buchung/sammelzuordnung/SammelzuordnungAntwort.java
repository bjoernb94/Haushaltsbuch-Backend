package de.bochmann.haushaltsbuch.finanzen.buchung.sammelzuordnung;

import java.util.UUID;

/**
 * Das Ergebnis des gemeinsamen Zuordnens. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchungen
 * gemeinsam zuordnen“.
 */
record SammelzuordnungAntwort(UUID zuordnungId, int anzahl) {
}
