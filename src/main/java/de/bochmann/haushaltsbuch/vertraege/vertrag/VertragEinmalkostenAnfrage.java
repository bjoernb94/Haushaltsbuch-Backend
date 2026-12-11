package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Einmalkostenangabe;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Eintrag der Einmalkosten beim Anlegen und Ändern, {@code betrag} in der Währung des Vertrags. Fällig vor dem
 * Beginn oder nach dem Ende ist erlaubt, z.&nbsp;B. vorab bezahlte Hardware.
 *
 * @param bezeichnung wofür die Kosten anfallen; im Formular „Wofür“
 */
record VertragEinmalkostenAnfrage(
		@NotNull @Size(max = 200) String bezeichnung,
		@NotNull @Positive @Digits(integer = Geld.VORKOMMASTELLEN, fraction = Geld.NACHKOMMASTELLEN) BigDecimal betrag,
		@NotNull @PlausiblesDatum LocalDate faelligAm) implements Einmalkostenangabe {

	VertragEinmalkosten einmalkosten() {
		return new VertragEinmalkosten(bezeichnung, betrag, faelligAm);
	}

}
