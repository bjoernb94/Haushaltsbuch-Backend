package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontostandbetrag;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandbestaetigung;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Die Übernahme eines Imports: der Buchungsstand der Vorschau, die der Nutzer gesehen hat, und alle Entscheidungen
 * wie bei {@link KontoimportEntscheidungen}, damit keine verzögert gespeicherte verloren geht. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Import übernehmen“.
 *
 * @param buchungsstand Pflicht, damit eine Übernahme ohne ihn nicht still eine veraltete Vorschau speichert
 */
record KontoimportUebernahme(
		@NotNull Long buchungsstand,
		@Nullable Kontostandbestaetigung kontostandAntwort,
		@Kontostandbetrag @Nullable String kontostandBetrag,
		@Nullable List<@NotNull @Valid KontoimportDateiEntscheidung> dateien,
		@Nullable List<@NotNull @Valid KontoimportNichtGefundenEntscheidung> nichtGefunden) {

	KontoimportEntscheidungen entscheidungen() {
		return new KontoimportEntscheidungen(kontostandAntwort, kontostandBetrag, dateien, nichtGefunden);
	}

}
