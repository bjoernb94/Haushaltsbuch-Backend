package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Monatsbilanz;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * Einnahmen und Ausgaben des letzten Monats, den die Auszüge eines Kontos ganz abdecken (KO-8), in der Währung des
 * Kontos; siehe {@code docs/api/finanzen.md}, Abschnitt „Bankkonto abrufen“.
 */
record MonatsbilanzAntwort(YearMonth monat, BigDecimal einnahmen, BigDecimal ausgaben) {

	static @Nullable MonatsbilanzAntwort aus(@Nullable Monatsbilanz bilanz, int nachkommastellen) {
		return bilanz == null ? null : new MonatsbilanzAntwort(bilanz.monat(),
				Geld.fuerAusgabe(bilanz.einnahmen(), nachkommastellen),
				Geld.fuerAusgabe(bilanz.ausgaben(), nachkommastellen));
	}

}
