package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Die Buchungen eines Monats. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchungen auflisten“. */
record BuchungsmonatAntwort(YearMonth monat, @Nullable BigDecimal summe, List<MonatsbuchungAntwort> buchungen) {

	BuchungsmonatAntwort {
		buchungen = List.copyOf(buchungen);
	}

}
