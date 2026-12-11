package de.bochmann.haushaltsbuch.shared.wechselkurse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.NavigableMap;

/** Woher die Euro-Referenzkurse kommen: im Betrieb die EZB ({@link EzbKursquelle}), in Tests eine Attrappe. */
interface Kursquelle {

	/**
	 * Alle Kurse im Zeitraum (beide Tage eingeschlossen) für alle Währungen, die die Quelle kennt, in einer Anfrage.
	 *
	 * @return je ISO-Code die Einheiten der Währung je Euro nach Tag; Tage ohne Kurs fehlen, ein Zeitraum ohne Kurse
	 *         ergibt eine leere Map
	 * @throws RuntimeException wenn die Quelle nicht erreichbar ist oder Unlesbares liefert
	 */
	Map<String, NavigableMap<LocalDate, BigDecimal>> laden(LocalDate von, LocalDate bis);

}
