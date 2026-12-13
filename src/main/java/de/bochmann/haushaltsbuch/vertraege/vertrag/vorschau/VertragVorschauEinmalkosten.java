package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Einmalkostenangabe;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Feldlaengen;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine Zeile der Einmalkosten in der Vorschau: geprüft wie {@code VertragEinmalkostenAnfrage}, aber ohne Pflicht.
 * Unvollständige Zeilen ignoriert die Vorschau ({@code docs/api/vertraege.md}, Abschnitt „Vorschau“).
 */
public record VertragVorschauEinmalkosten(
		@Size(max = Feldlaengen.BEZEICHNUNG) @Nullable String bezeichnung,
		@Preisbetrag @Nullable BigDecimal betrag,
		@PlausiblesDatum @Nullable LocalDate faelligAm) implements Einmalkostenangabe {
}
