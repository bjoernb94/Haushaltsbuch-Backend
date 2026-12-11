package de.bochmann.haushaltsbuch.shared.wechselkurse;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Ersetzt in Spring-Tests ({@code IntegrationTest}, {@code ModuleTest}) die EZB durch feste Kurse: an jedem Werktag
 * derselbe Kurs je Währung ({@link #jeEuro}), am Wochenende keiner. So geht kein Test ins Internet, und Umrechnungen
 * lassen sich nachrechnen. Feinheiten wie der Kurs am Abbuchungstag prüfen Tests ohne Spring.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FesteKurse {

	private static final Map<Waehrung, BigDecimal> KURSE = Map.ofEntries(
			Map.entry(Waehrung.USD, new BigDecimal("1.10")),
			Map.entry(Waehrung.GBP, new BigDecimal("0.85")),
			Map.entry(Waehrung.CHF, new BigDecimal("0.95")),
			Map.entry(Waehrung.DKK, new BigDecimal("7.46")),
			Map.entry(Waehrung.SEK, new BigDecimal("11.20")),
			Map.entry(Waehrung.NOK, new BigDecimal("11.70")),
			Map.entry(Waehrung.PLN, new BigDecimal("4.25")),
			Map.entry(Waehrung.CZK, new BigDecimal("25.00")),
			Map.entry(Waehrung.HUF, new BigDecimal("400.00")),
			Map.entry(Waehrung.RON, new BigDecimal("5.00")),
			Map.entry(Waehrung.ISK, new BigDecimal("150.00")),
			Map.entry(Waehrung.TRY, new BigDecimal("40.00")));

	/** Einheiten der Währung je Euro, an jedem Werktag; bei EUR 1. */
	public static BigDecimal jeEuro(Waehrung waehrung) {
		return waehrung == Waehrung.EUR ? BigDecimal.ONE : KURSE.get(waehrung);
	}

	@Bean
	@Primary
	Kursquelle festeKursquelle() {
		return (von, bis) -> {
			var kurse = new HashMap<String, NavigableMap<LocalDate, BigDecimal>>();
			for (LocalDate tag = von; !tag.isAfter(bis); tag = tag.plusDays(1)) {
				if (tag.getDayOfWeek() == DayOfWeek.SATURDAY || tag.getDayOfWeek() == DayOfWeek.SUNDAY) {
					continue;
				}
				for (var kurs : KURSE.entrySet()) {
					kurse.computeIfAbsent(kurs.getKey().name(), code -> new TreeMap<>()).put(tag, kurs.getValue());
				}
			}
			return kurse;
		};
	}

}
