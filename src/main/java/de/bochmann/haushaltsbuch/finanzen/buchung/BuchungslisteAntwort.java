package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.time.YearMonth;
import java.util.List;

/**
 * Eine Seite der Buchungen eines Kontos, nach Monaten (KO-2). Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Buchungen auflisten“.
 *
 * @param waehrung die Währung aller Beträge, einmal für die ganze Liste
 */
record BuchungslisteAntwort(Waehrung waehrung, List<BuchungsmonatAntwort> monate,
		@Nullable YearMonth naechsterMonat) {

	BuchungslisteAntwort {
		monate = List.copyOf(monate);
	}

}
