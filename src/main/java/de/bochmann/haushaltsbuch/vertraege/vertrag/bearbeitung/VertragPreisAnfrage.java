package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * Ein Eintrag der Preisliste beim Anlegen und Ändern; Felder siehe {@code docs/api/vertraege.md}, Abschnitt „Preise“.
 * Die Regeln über die ganze Liste prüfen die Constraints an {@link VertragAnfrage#preise()} und die
 * {@code Vertragsregeln}.
 */
record VertragPreisAnfrage(
		@NotNull @PlausiblesDatum String gueltigAb,
		@NotNull @Preisbetrag String betrag,
		@Nullable Boolean automatisch) implements Preisangabe {
}
