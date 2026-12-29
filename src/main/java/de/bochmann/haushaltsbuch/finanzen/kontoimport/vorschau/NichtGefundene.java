package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.NichtGefundenAuswahl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Die nicht gefundenen Buchungen (PR-10, KS-11), ein Schritt der {@link Vorschauberechnung}: Buchungen von Hand, die
 * nach dem Import in keinem Auszug stehen, an einem Tag, den ein Auszug abdeckt, alte oder neue. Ohne die mit einer
 * Dublette auf „Beide behalten“: Jede Buchung von Hand bekommt in einem Import nur eine Frage, und „Beide behalten“
 * behält sie schon. Voreingestellt bleiben sie; gelöschte zählen nach dem Import nicht mehr.
 */
final class NichtGefundene {

	private NichtGefundene() {
	}

	/** @param buchungen nach Tag, dann in der Reihenfolge, in der sie angelegt wurden */
	record Ergebnis(List<Vorschau.NichtGefunden> buchungen) {

		Ergebnis {
			buchungen = List.copyOf(buchungen);
		}

		Set<UUID> geloescht() {
			return buchungen.stream()
					.filter(buchung -> buchung.auswahl() == NichtGefundenAuswahl.LOESCHEN)
					.map(Vorschau.NichtGefunden::buchung)
					.collect(Collectors.toSet());
		}

	}

	/**
	 * @param auszuege alle Auszüge nach dem Import, alte und neue
	 * @param eingaben die gespeicherte Auswahl; gibt es eine Buchung doppelt, gilt die letzte
	 */
	static Ergebnis finden(List<Bestandsbuchung> buchungen, Zusammenfuehrung.Ergebnis zusammenfuehrung,
			List<Auszug> auszuege, List<Vorschauberechnung.NichtGefundenEingabe> eingaben) {
		Map<UUID, NichtGefundenAuswahl> auswahl = new HashMap<>();
		eingaben.forEach(eingabe -> auswahl.put(eingabe.buchung(), eingabe.auswahl()));
		List<Vorschau.NichtGefunden> ergebnis = new ArrayList<>();
		for (int stelle = 0; stelle < buchungen.size(); stelle++) {
			Bestandsbuchung buchung = buchungen.get(stelle);
			if (buchung.herkunft() != Buchungsherkunft.VON_HAND
					|| zusammenfuehrung.zusammengefuehrt().containsKey(stelle)
					|| zusammenfuehrung.beideBehalten().contains(stelle)
					|| auszuege.stream().noneMatch(auszug -> enthaelt(auszug.zeitraum(), buchung.datum()))) {
				continue;
			}
			ergebnis.add(new Vorschau.NichtGefunden(buchung.id(), buchung.datum(), buchung.betrag(), buchung.name(),
					buchung.verwendungszweck(), auswahl.getOrDefault(buchung.id(), NichtGefundenAuswahl.BEHALTEN)));
		}
		ergebnis.sort(Comparator.comparing(Vorschau.NichtGefunden::datum));
		return new Ergebnis(ergebnis);
	}

	private static boolean enthaelt(Auszugszeitraum zeitraum, LocalDate tag) {
		return !tag.isBefore(zeitraum.von()) && !tag.isAfter(zeitraum.bis());
	}

}
