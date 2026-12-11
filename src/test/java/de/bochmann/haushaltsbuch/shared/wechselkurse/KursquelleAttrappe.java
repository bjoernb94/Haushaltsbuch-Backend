package de.bochmann.haushaltsbuch.shared.wechselkurse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Kurse wie von der EZB, mit Protokoll der Anfragen; {@link #faellt} lässt jede Anfrage scheitern. */
class KursquelleAttrappe implements Kursquelle {

	private final Map<String, TreeMap<LocalDate, BigDecimal>> kurse = new HashMap<>();

	/** Je Anfrage {@code von..bis}. */
	final List<String> anfragen = new ArrayList<>();

	boolean faellt;

	KursquelleAttrappe kurs(String code, String tag, String wert) {
		kurse.computeIfAbsent(code, c -> new TreeMap<>()).put(LocalDate.parse(tag), new BigDecimal(wert));
		return this;
	}

	@Override
	public Map<String, NavigableMap<LocalDate, BigDecimal>> laden(LocalDate von, LocalDate bis) {
		anfragen.add(von + ".." + bis);
		if (faellt) {
			throw new IllegalStateException("EZB nicht erreichbar");
		}
		var ergebnis = new HashMap<String, NavigableMap<LocalDate, BigDecimal>>();
		kurse.forEach((code, reihe) -> {
			var tage = new TreeMap<>(reihe.subMap(von, true, bis, true));
			if (!tage.isEmpty()) {
				ergebnis.put(code, tage);
			}
		});
		return ergebnis;
	}

}
