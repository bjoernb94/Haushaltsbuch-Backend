package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Die Auswahl je Datei und je Dublette, ein Schritt der {@link Vorschauberechnung}. Eine Datei, die nur aus Dubletten
 * besteht, ist voreingestellt ausgelassen (PR-11), jede andere zusammengeführt (PR-4). Ausgelassen wird nur eine
 * solche Datei; eine gespeicherte Auswahl „Auslassen“ zählt sonst als „Zusammenführen“. Eine Dublette folgt der Auswahl
 * ihrer Datei, wenn der Nutzer sie nicht einzeln gewählt hat.
 */
final class Dateiauswahlen {

	private Dateiauswahlen() {
	}

	/**
	 * @param auswahlJeDatei die Auswahl je Datei mit Zeitraum, als Stelle in der Liste der Dateien
	 * @param eingabeJeDatei die gespeicherte Eingabe je Datei
	 */
	record Ergebnis(Map<Integer, Dateiauswahl> auswahlJeDatei,
			Map<Integer, Vorschauberechnung.Dateieingabe> eingabeJeDatei) {

		Ergebnis {
			auswahlJeDatei = Map.copyOf(auswahlJeDatei);
			eingabeJeDatei = Map.copyOf(eingabeJeDatei);
		}

		/** {@code null} für eine Datei ohne Zeitraum. */
		@Nullable Dateiauswahl auswahl(int datei) {
			return auswahlJeDatei.get(datei);
		}

		boolean ausgelassen(int datei) {
			return auswahl(datei) == Dateiauswahl.AUSLASSEN;
		}

		/** Die einzeln gewählte Auswahl einer Dublette, sonst die ihrer Datei. */
		Dublettenauswahl einzelauswahl(int datei, int position) {
			for (Vorschau.Einzeln einzeln : einzeln(datei)) {
				if (einzeln.position() == position) {
					return einzeln.auswahl();
				}
			}
			return fuerAlle(auswahl(datei));
		}

		/** Die gespeicherten einzelnen Auswahlen der Datei, wie eingegeben. */
		List<Vorschau.Einzeln> einzeln(int datei) {
			Vorschauberechnung.Dateieingabe eingabe = eingabeJeDatei.get(datei);
			return eingabe == null ? List.of() : eingabe.einzeln();
		}

	}

	/**
	 * @param mitZeitraum die Dateien mit Zeitraum; nur sie bekommen eine Auswahl
	 * @param eingaben die gespeicherten Eingaben je Datei; gibt es eine Datei doppelt, gilt die letzte
	 */
	static Ergebnis waehlen(List<Vorschaudatei> dateien, Dublettenabgleich.Ergebnis abgleich, List<Integer> mitZeitraum,
			List<Vorschauberechnung.Dateieingabe> eingaben) {
		Map<Integer, Vorschauberechnung.Dateieingabe> eingabeJeDatei = new HashMap<>();
		eingaben.forEach(eingabe -> eingabeJeDatei.put(eingabe.datei(), eingabe));
		Map<Integer, Dateiauswahl> auswahlJeDatei = new HashMap<>();
		for (int stelle : mitZeitraum) {
			Vorschauberechnung.Dateieingabe eingabe = eingabeJeDatei.get(stelle);
			auswahlJeDatei.put(stelle, auswahl(nurDubletten(dateien, abgleich, stelle),
					eingabe == null ? null : eingabe.auswahl()));
		}
		return new Ergebnis(auswahlJeDatei, eingabeJeDatei);
	}

	/** Die Auswahl, die für alle Dubletten einer Datei gilt. */
	static Dublettenauswahl fuerAlle(@Nullable Dateiauswahl auswahl) {
		return auswahl == Dateiauswahl.BEIDE_BEHALTEN ? Dublettenauswahl.BEIDE_BEHALTEN
				: Dublettenauswahl.ZUSAMMENFUEHREN;
	}

	/**
	 * Ob alle Buchungen der Datei schon in einem Auszug stehen, im Konto oder in einer anderen Datei (PR-11). Treffer
	 * mit Buchungen von Hand zählen nicht: Erst die Datei bringt sie in einen Auszug.
	 */
	static boolean nurDubletten(List<Vorschaudatei> dateien, Dublettenabgleich.Ergebnis abgleich, int stelle) {
		int zeilen = dateien.get(stelle).zeilen().size();
		return zeilen > 0 && IntStream.range(0, zeilen).allMatch(position -> abgleich.zu(stelle, position)
				.filter(dublette -> dublette.treffer() != Treffer.UNSICHER_VON_HAND)
				.isPresent());
	}

	private static Dateiauswahl auswahl(boolean nurDubletten, @Nullable Dateiauswahl gespeichert) {
		if (gespeichert == null) {
			return nurDubletten ? Dateiauswahl.AUSLASSEN : Dateiauswahl.ZUSAMMENFUEHREN;
		}
		return gespeichert == Dateiauswahl.AUSLASSEN && !nurDubletten ? Dateiauswahl.ZUSAMMENFUEHREN : gespeichert;
	}

}
