package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import org.jspecify.annotations.Nullable;

/**
 * Die Kontostände für die Rückfrage vor dem Löschen (BU-3). Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Buchung löschen“.
 */
record BuchungLoeschvorschauAntwort(Betrag kontostandVorher, @Nullable Betrag kontostandNachher) {
}
