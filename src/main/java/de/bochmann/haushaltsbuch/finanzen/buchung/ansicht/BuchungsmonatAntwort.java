package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Die Buchungen eines Monats. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchungen auflisten“. */
public record BuchungsmonatAntwort(YearMonth monat, @Nullable BigDecimal summe, BigDecimal einnahmen,
		BigDecimal ausgaben, List<MonatsbuchungAntwort> buchungen) {

	public BuchungsmonatAntwort {
		buchungen = List.copyOf(buchungen);
	}

}
