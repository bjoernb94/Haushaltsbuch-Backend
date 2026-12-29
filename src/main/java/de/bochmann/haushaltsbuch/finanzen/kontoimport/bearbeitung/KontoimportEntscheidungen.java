package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontostandbetrag;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandbestaetigung;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Die Eingaben des Nutzers in der Vorschau, alle auf einmal; sie ersetzen die gespeicherten. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Entscheidungen speichern“. Die Stellen der Währung prüft der
 * {@link KontoimportService}, weil sie am Konto steht; ob die Dateien zum Import gehören, ebenso.
 *
 * @param dateien {@code null} wie leer, damit eine Anfrage nur zum Kontostand ohne das Feld auskommt
 * @param nichtGefunden {@code null} wie leer
 */
record KontoimportEntscheidungen(
		@Nullable Kontostandbestaetigung kontostandAntwort,
		@Kontostandbetrag @Nullable String kontostandBetrag,
		@Nullable List<@NotNull @Valid KontoimportDateiEntscheidung> dateien,
		@Nullable List<@NotNull @Valid KontoimportNichtGefundenEntscheidung> nichtGefunden) {
}
