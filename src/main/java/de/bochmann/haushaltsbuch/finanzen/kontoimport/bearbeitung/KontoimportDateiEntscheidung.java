package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Die Auswahl für die Dubletten einer Datei in {@link KontoimportEntscheidungen}. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Entscheidungen speichern“.
 *
 * @param auswahl {@code null}: die Voreinstellung
 * @param einzeln {@code null} wie leer
 */
record KontoimportDateiEntscheidung(
		@NotNull UUID dateiId,
		@Nullable Dateiauswahl auswahl,
		@Nullable List<@NotNull @Valid KontoimportDublettenEntscheidung> einzeln) {
}
