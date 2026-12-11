package de.bochmann.haushaltsbuch.vertraege.vertrag;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein Eintrag der Einmalkosten in der Antwort, wie in {@link VertragEinmalkostenAnfrage}. */
record VertragEinmalkostenAntwort(String bezeichnung, BigDecimal betrag, LocalDate faelligAm) {

	static VertragEinmalkostenAntwort aus(VertragEinmalkosten einmalkosten) {
		return new VertragEinmalkostenAntwort(einmalkosten.bezeichnung(), einmalkosten.betrag(),
				einmalkosten.faelligAm());
	}

}
