package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine Preiszeile der Vorschau: geprüft wie {@code VertragPreisAnfrage}, aber ohne Pflicht. Unvollständige Zeilen
 * ignoriert die Vorschau ({@code docs/api/vertraege.md}, Abschnitt „Vorschau“).
 */
public record VertragVorschauPreis(
		@PlausiblesDatum @Nullable LocalDate gueltigAb,
		@Preisbetrag @Nullable BigDecimal betrag,
		@Nullable Boolean automatisch) implements Preisangabe {
}
