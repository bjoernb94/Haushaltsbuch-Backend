package de.bochmann.haushaltsbuch.shared.export;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Eine CSV-Datei des Datenexports, immer im selben Format, unabhängig von Sprache und Format des Nutzers: Komma als
 * Trennzeichen, Texte bei Bedarf in Anführungszeichen (RFC 4180), Datum {@code JJJJ-MM-TT}, Zeitpunkte in UTC,
 * Dezimalpunkt. Texte stehen unverändert da, auch wenn eine Tabellenkalkulation sie als Formel läse.
 *
 * @param name         Name ohne Endung, deutsch, z.&nbsp;B. {@code vertrag_preise}
 * @param beschreibung Inhalt der Datei für {@code LIESMICH.txt}
 * @param spalten      deutsche Namen; Verweise auf andere Dateien heißen {@code <objekt>_id}
 * @param zeilen       je Zeile ein Wert je Spalte, {@code null} bleibt leer
 */
public record Exportdatei(String name, Beschreibung beschreibung, List<String> spalten,
		List<List<@Nullable Object>> zeilen) {

	private static final String ZEILENENDE = "\r\n";

	public Exportdatei {
		spalten = List.copyOf(spalten);
		zeilen = List.copyOf(zeilen);
		for (List<?> zeile : zeilen) {
			if (zeile.size() != spalten.size()) {
				throw new IllegalArgumentException("%s.csv has %d columns, but a row has %d values."
						.formatted(name, spalten.size(), zeile.size()));
			}
		}
	}

	public String csv() {
		var csv = new StringBuilder(String.join(",", spalten)).append(ZEILENENDE);
		for (List<?> zeile : zeilen) {
			csv.append(zeile.stream().map(wert -> maskiert(text(wert))).collect(Collectors.joining(",")))
					.append(ZEILENENDE);
		}
		return csv.toString();
	}

	/** Ohne Zeilen, damit keine Daten ins Log geraten. */
	@Override
	public String toString() {
		return "Exportdatei[name=%s, zeilen=%d]".formatted(name, zeilen.size());
	}

	/** Nur bekannte Typen, damit kein {@code toString()} eines Objekts in den Export gerät. */
	private static String text(@Nullable Object wert) {
		return switch (wert) {
			case null -> "";
			case String text -> text;
			case BigDecimal zahl -> zahl.toPlainString();
			case Enum<?> konstante -> konstante.name();
			case Integer zahl -> zahl.toString();
			case Boolean jaNein -> jaNein.toString();
			case LocalDate datum -> datum.toString();
			case Instant zeitpunkt -> zeitpunkt.toString();
			case UUID id -> id.toString();
			default -> throw new IllegalArgumentException("Unsupported type in export: " + wert.getClass().getName());
		};
	}

	private static String maskiert(String text) {
		boolean noetig = text.chars().anyMatch(zeichen -> zeichen == ',' || zeichen == '"' || zeichen == '\n'
				|| zeichen == '\r');
		return noetig ? '"' + text.replace("\"", "\"\"") + '"' : text;
	}

}
