package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Sucht die Dubletten eines Imports (Spec „Dubletten“, ADR 0051), ohne Spring und Datenbank und ohne die Auswahl des
 * Nutzers: Die bestimmt nur, was aus einem Treffer wird ({@link Dateiauswahlen}, {@link Zusammenfuehrung}).
 * <ul>
 *   <li><b>Rangfolge der Dateien:</b> Die Dateien werden nacheinander abgeglichen, jede mit dem Konto und mit den
 *   Dateien vor ihr. Vorne steht eine Datei mit Saldo, dann eine CSV, dann die, die früher beginnt, dann die früher
 *   hochgeladene. So bekommt bei CSV und PDF desselben Monats die Datei ohne Saldo die Dubletten, und der Text der
 *   CSV gilt, wenn beide gleich gut sind.</li>
 *   <li><b>Gegenstücke</b> sind die gespeicherten Buchungen des Kontos und die Zeilen früherer Dateien, die selbst
 *   keinen Treffer haben. Zeilen derselben Datei sind keine Gegenstücke füreinander.</li>
 *   <li><b>Nach Anzahl:</b> Jedes Gegenstück gehört je Datei zu höchstens einer Zeile, jede Zeile zu höchstens einem
 *   Gegenstück. Zweimal derselbe Einkauf in der Datei und einmal im Konto ergibt eine Dublette und eine neue
 *   Buchung.</li>
 *   <li><b>Stufen:</b> erst {@link Treffer#EINDEUTIG} (gleicher Tag, Betrag und Text), dann
 *   {@link Treffer#UNSICHER_SCHON_IMPORTIERT} (gleicher Tag und Betrag), beide gegen Buchungen aus Auszügen und
 *   Zeilen; zuletzt {@link Treffer#UNSICHER_VON_HAND} gegen Buchungen von Hand mit gleichem Betrag bis zum letzten Tag
 *   des Imports, die mit dem nächstliegenden Datum zuerst. Text sind Name laut Bank und Verwendungszweck ohne
 *   Leerraum; der eigene Name zählt nicht (BU-5).</li>
 *   <li><b>Gleichstand:</b> Bei gleich guten Gegenstücken gilt das zuerst angelegte, dann die Zeile der früheren Datei
 *   in der Rangfolge; bei gleichem Abstand das frühere Datum.</li>
 * </ul>
 */
final class Dublettenabgleich {

	private Dublettenabgleich() {
	}

	/** Eine Zeile einer Datei: Stelle der Datei im Import und der Zeile im Auszug. */
	record Stelle(int datei, int position) {
	}

	/**
	 * Wozu eine Zeile eine Dublette ist: eine gespeicherte Buchung (Stelle in der Liste) oder eine Zeile einer
	 * früheren Datei; genau eins von beiden.
	 */
	record Gegenstueck(@Nullable Integer buchung, @Nullable Stelle zeile) {
	}

	record Dublette(Treffer treffer, Gegenstueck gegenstueck) {
	}

	/**
	 * @param rangfolge die Dateien mit Buchungen in der Reihenfolge des Abgleichs
	 * @param dubletten je Zeile mit Treffer; Zeilen ohne fehlen
	 */
	record Ergebnis(List<Integer> rangfolge, Map<Stelle, Dublette> dubletten) {

		Ergebnis {
			rangfolge = List.copyOf(rangfolge);
			dubletten = Map.copyOf(dubletten);
		}

		Optional<Dublette> zu(int datei, int position) {
			return Optional.ofNullable(dubletten.get(new Stelle(datei, position)));
		}

	}

	/** Ein mögliches Gegenstück, mit dem Text ohne Leerraum. */
	private record Kandidat(Gegenstueck gegenstueck, LocalDate datum, BigDecimal betrag, boolean vonHand,
			String text) {
	}

	private record Schluessel(LocalDate datum, BigDecimal betrag) {
	}

	/**
	 * @param buchungen die gespeicherten Buchungen des Kontos, in der Reihenfolge, in der sie angelegt wurden
	 * @param dateien alle Dateien des Imports in der Reihenfolge des Hochladens
	 */
	static Ergebnis abgleichen(List<Bestandsbuchung> buchungen, List<Vorschaudatei> dateien) {
		List<Integer> rangfolge = rangfolge(dateien);
		Optional<LocalDate> letzterTag = rangfolge.stream()
				.map(stelle -> dateien.get(stelle).zeitraum().orElseThrow())
				.map(Auszugszeitraum::bis)
				.max(Comparator.naturalOrder());
		if (letzterTag.isEmpty()) {
			return new Ergebnis(rangfolge, Map.of());
		}
		List<Kandidat> kandidaten = kandidaten(buchungen, letzterTag.get());
		Map<Stelle, Dublette> dubletten = new HashMap<>();
		for (int datei : rangfolge) {
			List<Vorschaudatei.Zeile> zeilen = dateien.get(datei).zeilen();
			boolean[] belegt = new boolean[kandidaten.size()];
			Map<Integer, Dublette> treffer = new HashMap<>();
			ausAuszugZuordnen(zeilen, kandidaten, belegt, treffer);
			vonHandZuordnen(zeilen, kandidaten, belegt, treffer);
			for (int position = 0; position < zeilen.size(); position++) {
				Dublette dublette = treffer.get(position);
				if (dublette != null) {
					dubletten.put(new Stelle(datei, position), dublette);
				}
				else {
					Vorschaudatei.Zeile zeile = zeilen.get(position);
					kandidaten.add(new Kandidat(new Gegenstueck(null, new Stelle(datei, position)), zeile.datum(),
							zeile.betrag(), false, text(zeile.name(), zeile.verwendungszweck())));
				}
			}
		}
		return new Ergebnis(rangfolge, dubletten);
	}

	private static List<Integer> rangfolge(List<Vorschaudatei> dateien) {
		return IntStream.range(0, dateien.size()).boxed()
				.filter(stelle -> dateien.get(stelle).zeitraum().isPresent())
				.sorted(Comparator.comparing((Integer stelle) -> !dateien.get(stelle).mitSaldo())
						.thenComparing(stelle -> dateien.get(stelle).format() != Dateiformat.CSV)
						.thenComparing(stelle -> dateien.get(stelle).zeitraum().orElseThrow().von())
						.thenComparing(Comparator.naturalOrder()))
				.toList();
	}

	/** Die gespeicherten Buchungen als Gegenstücke; Buchungen von Hand nach dem letzten Tag des Imports nicht. */
	private static List<Kandidat> kandidaten(List<Bestandsbuchung> buchungen, LocalDate letzterTag) {
		List<Kandidat> kandidaten = new ArrayList<>();
		for (int stelle = 0; stelle < buchungen.size(); stelle++) {
			Bestandsbuchung buchung = buchungen.get(stelle);
			boolean vonHand = buchung.herkunft() == Buchungsherkunft.VON_HAND;
			if (vonHand && buchung.datum().isAfter(letzterTag)) {
				continue;
			}
			kandidaten.add(new Kandidat(new Gegenstueck(stelle, null), buchung.datum(), buchung.betrag(), vonHand,
					text(buchung.nameLautBank(), buchung.verwendungszweck())));
		}
		return kandidaten;
	}

	/** Gegen Buchungen aus Auszügen und Zeilen: erst mit gleichem Text, dann ohne; je Seite höchstens einmal. */
	private static void ausAuszugZuordnen(List<Vorschaudatei.Zeile> zeilen, List<Kandidat> kandidaten,
			boolean[] belegt, Map<Integer, Dublette> treffer) {
		Map<Schluessel, List<Integer>> ausAuszug = new HashMap<>();
		for (int k = 0; k < kandidaten.size(); k++) {
			Kandidat kandidat = kandidaten.get(k);
			if (!kandidat.vonHand()) {
				ausAuszug.computeIfAbsent(new Schluessel(kandidat.datum(), kandidat.betrag()),
						schluessel -> new ArrayList<>()).add(k);
			}
		}
		for (boolean gleicherText : new boolean[] {true, false}) {
			for (int position = 0; position < zeilen.size(); position++) {
				if (treffer.containsKey(position)) {
					continue;
				}
				Vorschaudatei.Zeile zeile = zeilen.get(position);
				String text = text(zeile.name(), zeile.verwendungszweck());
				for (int k : ausAuszug.getOrDefault(new Schluessel(zeile.datum(), zeile.betrag()), List.of())) {
					if (!belegt[k] && (!gleicherText || kandidaten.get(k).text().equals(text))) {
						belegt[k] = true;
						treffer.put(position, new Dublette(gleicherText ? Treffer.EINDEUTIG
								: Treffer.UNSICHER_SCHON_IMPORTIERT, kandidaten.get(k).gegenstueck()));
						break;
					}
				}
			}
		}
	}

	/** Paare mit gleichem Betrag, das nächstliegende Datum zuerst; jede Seite höchstens einmal. */
	private static void vonHandZuordnen(List<Vorschaudatei.Zeile> zeilen, List<Kandidat> kandidaten,
			boolean[] belegt, Map<Integer, Dublette> treffer) {
		Map<BigDecimal, List<Integer>> vonHand = new HashMap<>();
		for (int k = 0; k < kandidaten.size(); k++) {
			if (kandidaten.get(k).vonHand() && !belegt[k]) {
				vonHand.computeIfAbsent(kandidaten.get(k).betrag(), betrag -> new ArrayList<>()).add(k);
			}
		}
		record Paar(int position, int kandidat, long abstand, LocalDate datum) {
		}
		List<Paar> paare = new ArrayList<>();
		for (int position = 0; position < zeilen.size(); position++) {
			if (treffer.containsKey(position)) {
				continue;
			}
			Vorschaudatei.Zeile zeile = zeilen.get(position);
			for (int k : vonHand.getOrDefault(zeile.betrag(), List.of())) {
				LocalDate datum = kandidaten.get(k).datum();
				paare.add(new Paar(position, k, Math.abs(ChronoUnit.DAYS.between(datum, zeile.datum())), datum));
			}
		}
		paare.sort(Comparator.comparingLong(Paar::abstand)
				.thenComparing(Paar::datum)
				.thenComparingInt(Paar::kandidat)
				.thenComparingInt(Paar::position));
		for (Paar paar : paare) {
			if (!belegt[paar.kandidat()] && !treffer.containsKey(paar.position())) {
				belegt[paar.kandidat()] = true;
				treffer.put(paar.position(), new Dublette(Treffer.UNSICHER_VON_HAND,
						kandidaten.get(paar.kandidat()).gegenstueck()));
			}
		}
	}

	/** Name laut Bank und Verwendungszweck ohne Leerraum: CSV und PDF setzen die Leerzeichen verschieden. */
	static String text(@Nullable String name, @Nullable String verwendungszweck) {
		return ohneLeerraum(name) + '\u0000' + ohneLeerraum(verwendungszweck);
	}

	private static String ohneLeerraum(@Nullable String text) {
		if (text == null) {
			return "";
		}
		StringBuilder ergebnis = new StringBuilder(text.length());
		text.codePoints()
				.filter(zeichen -> !Character.isWhitespace(zeichen) && !Character.isSpaceChar(zeichen))
				.forEach(ergebnis::appendCodePoint);
		return ergebnis.toString();
	}

}
