package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontostandbetrag;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandantwort;
import org.jspecify.annotations.Nullable;

/**
 * Die Eingaben des Nutzers in der Vorschau, alle auf einmal; sie ersetzen die gespeicherten. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Entscheidungen speichern“. Die Stellen der Währung prüft der
 * {@link KontoimportService}, weil sie am Konto steht.
 */
record KontoimportEntscheidungen(
		@Nullable Kontostandantwort kontostandAntwort,
		@Kontostandbetrag @Nullable String kontostandBetrag) {
}
