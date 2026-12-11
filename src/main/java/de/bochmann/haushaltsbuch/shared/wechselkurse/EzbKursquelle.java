package de.bochmann.haushaltsbuch.shared.wechselkurse;

import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Euro-Referenzkurse aus dem EZB Data Portal: Dataflow {@code EXR}, Serie {@code D.<Währungen>.EUR.SP00.A}
 * (tägliche Kurse, Einheiten der Währung je Euro) als CSV ohne Beschreibungsspalten
 * ({@code format=csvdata&detail=dataonly}). Kostenlos und ohne Schlüssel.
 * <p>
 * Ein Zeitraum ohne Kurse (Wochenende, nur Zukunft) kommt als leere Antwort oder 404; beides ist kein Fehler.
 */
class EzbKursquelle implements Kursquelle {

	/**
	 * Die Währungen, deren Kurse geladen werden: alle zulässigen Währungen aus #30 außer EUR. Solange das Enum
	 * {@code Waehrung} nur EUR kennt, steht die Liste hier; mit #30 entfällt sie, geladen wird dann das Enum.
	 */
	static final List<String> WAEHRUNGEN = List.of(
			"USD", "GBP", "CHF", "DKK", "SEK", "NOK", "PLN", "CZK", "HUF", "RON", "ISK", "TRY");

	private final RestClient restClient;

	/** @param restClient zeigt auf {@code .../service/data/EXR} */
	EzbKursquelle(RestClient restClient) {
		this.restClient = restClient;
	}

	@Override
	public Map<String, NavigableMap<LocalDate, BigDecimal>> laden(LocalDate von, LocalDate bis) {
		String csv;
		try {
			csv = restClient.get()
					.uri(uri -> uri.pathSegment("D." + String.join("+", WAEHRUNGEN) + ".EUR.SP00.A")
							.queryParam("format", "csvdata")
							.queryParam("detail", "dataonly")
							.queryParam("startPeriod", von)
							.queryParam("endPeriod", bis)
							.build())
					.retrieve()
					.body(String.class);
		}
		catch (HttpClientErrorException.NotFound keineKurse) {
			return Map.of();
		}
		return csv == null ? Map.of() : lesen(csv);
	}

	/** Liest die Spalten {@code CURRENCY}, {@code TIME_PERIOD} und {@code OBS_VALUE}; Zeilen ohne Wert fehlen. */
	static Map<String, NavigableMap<LocalDate, BigDecimal>> lesen(String csv) {
		List<String> zeilen = csv.lines().filter(zeile -> !zeile.isBlank()).toList();
		if (zeilen.isEmpty()) {
			return Map.of();
		}
		List<String> kopf = Arrays.asList(zeilen.getFirst().split(","));
		int waehrung = spalte(kopf, "CURRENCY");
		int tag = spalte(kopf, "TIME_PERIOD");
		int wert = spalte(kopf, "OBS_VALUE");
		Map<String, NavigableMap<LocalDate, BigDecimal>> kurse = new HashMap<>();
		for (String zeile : zeilen.subList(1, zeilen.size())) {
			String[] felder = zeile.split(",", -1);
			if (felder.length < kopf.size() || felder[wert].isBlank() || "NaN".equals(felder[wert])) {
				continue;
			}
			kurse.computeIfAbsent(felder[waehrung], code -> new TreeMap<>())
					.put(LocalDate.parse(felder[tag]), new BigDecimal(felder[wert]));
		}
		return kurse;
	}

	private static int spalte(List<String> kopf, String name) {
		int index = kopf.indexOf(name);
		if (index < 0) {
			throw new IllegalStateException("ECB response without column " + name + ": " + kopf);
		}
		return index;
	}

}
