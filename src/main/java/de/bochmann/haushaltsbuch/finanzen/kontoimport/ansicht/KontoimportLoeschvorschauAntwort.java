package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import org.jspecify.annotations.Nullable;

/**
 * Was das Löschen eines übernommenen Imports bewirkt, für die Rückfrage (IL-3). Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Import löschen“.
 */
record KontoimportLoeschvorschauAntwort(
		int geloeschteBuchungen,
		int wiederhergestellteBuchungen,
		int kategorienVonHand,
		Betrag kontostandVorher,
		@Nullable Betrag kontostandNachher,
		boolean einzigerImport) {
}
