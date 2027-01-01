package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Auszugsbuchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Was aus den gelesenen Zeilen wird, ein Schritt der {@link Vorschauberechnung}: Die Dubletten sucht der
 * {@link Dublettenabgleich}, hier zählt die Auswahl ({@link Dateiauswahlen}; PR-3, PR-4, PR-11). Dateien gehen in der
 * Rangfolge des Abgleichs.
 * <ul>
 *   <li>Eine zusammengeführte Dublette wird keine neue Buchung und zählt unter „schon vorhanden“. Ist ihr Gegenstück
 *   eine Buchung von Hand, steht die danach im Auszug, am Tag der Zeile; jede nur einmal, eine weitere Dublette mit
 *   ihr wird ihr nur zugeordnet. Ist es eine Buchung aus einem Auszug, wird sie zugeordnet. Ist es eine neue Zeile
 *   einer Datei weiter vorne, steht diese neue Buchung auch in dieser Datei.</li>
 *   <li>Entsteht eine Buchung in diesem Import, als neue oder als zusammengeführte von Hand, ergänzt jede weitere
 *   Datei mit ihr fehlende Angaben der Bank (#412); Name und Verwendungszweck bleiben die der vorderen Datei. Das
 *   gilt auch für eine ausgelassene Datei, dort nur bei eindeutigen Treffern, weil niemand über ihre Zeilen
 *   entschieden hat; PDF und CSV desselben Monats sind der häufigste Fall.</li>
 *   <li>Eine Buchung, die schon aus einem Auszug im Konto steht, <b>vervollständigt</b> jede Datei mit einer
 *   eindeutigen Dublette, die zusammengeführt oder ausgelassen ist (#413): Leere Angaben der Bank füllt sie in
 *   der Rangfolge der Dateien, vorhandene bleiben. Unsichere Treffer und „Beide behalten“ vervollständigen
 *   nichts.</li>
 *   <li>„Beide behalten“ macht die Dublette zu einer neuen Buchung; ist ihr Gegenstück eine Buchung von Hand, hat der
 *   Nutzer über die schon entschieden.</li>
 *   <li>Die Zeilen einer ausgelassenen Datei gelten als schon vorhanden.</li>
 * </ul>
 */
final class Zusammenfuehrung {

	/**
	 * @param neue neue Buchungen, in der Rangfolge der Dateien
	 * @param kontobuchungen dieselben, wie das Konto mit ihnen rechnet, mit dem Betrag wie gelesen
	 * @param schonVorhanden Zeilen, die keine neue Buchung werden
	 * @param zusammengefuehrt Buchungen von Hand, die mit einer Zeile zusammengeführt werden, als Stelle in der Liste
	 *        der Buchungen, mit dem Tag der Zeile
	 * @param beideBehalten Buchungen von Hand, deren Dublette „Beide behalten“ ist, als Stelle in der Liste der
	 *        Buchungen
	 * @param vervollstaendigungen nur Buchungen, an denen sich etwas ändert, in der Reihenfolge der Buchungen
	 */
	record Ergebnis(List<Uebernahmeplan.NeueBuchung> neue, List<Kontobuchung> kontobuchungen, int schonVorhanden,
			Map<Integer, LocalDate> zusammengefuehrt, Set<Integer> beideBehalten,
			List<Uebernahmeplan.Zusammenfuehrung> zusammenfuehrungen, List<Uebernahmeplan.Zuordnung> zuordnungen,
			List<Uebernahmeplan.Vervollstaendigung> vervollstaendigungen) {

		Ergebnis {
			neue = List.copyOf(neue);
			kontobuchungen = List.copyOf(kontobuchungen);
			zusammengefuehrt = Map.copyOf(zusammengefuehrt);
			beideBehalten = Set.copyOf(beideBehalten);
			zusammenfuehrungen = List.copyOf(zusammenfuehrungen);
			zuordnungen = List.copyOf(zuordnungen);
			vervollstaendigungen = List.copyOf(vervollstaendigungen);
		}

		/** Wie {@link Uebernahmeplan#bringtBuchungen}. */
		boolean bringtBuchungen() {
			return !neue.isEmpty() || !zusammenfuehrungen.isEmpty();
		}

	}

	private final List<Bestandsbuchung> buchungen;

	private final Dublettenabgleich.Ergebnis abgleich;

	private final List<Auszugsbuchung> neueZeilen = new ArrayList<>();

	private final List<Kontobuchung> kontobuchungen = new ArrayList<>();

	/** Je neue Buchung die Dateien, in denen sie steht, zuerst ihre eigene. */
	private final List<List<Integer>> neueInDateien = new ArrayList<>();

	private final Map<Dublettenabgleich.Stelle, Integer> neueJeStelle = new HashMap<>();

	private int schonVorhanden;

	private final Map<Integer, LocalDate> zusammengefuehrt = new HashMap<>();

	private final Set<Integer> beideBehalten = new HashSet<>();

	private final List<Uebernahmeplan.Zusammenfuehrung> zusammenfuehrungen = new ArrayList<>();

	/** Je Buchung von Hand, die zusammengeführt wird (Stelle in der Liste der Buchungen), ihre Stelle darin. */
	private final Map<Integer, Integer> zusammenfuehrungJeBuchung = new HashMap<>();

	private final List<Uebernahmeplan.Zuordnung> zuordnungen = new ArrayList<>();

	/** Je Buchung aus einem Auszug (Stelle in der Liste der Buchungen) ihre Angaben der Bank, so weit gefüllt. */
	private final Map<Integer, Bankangaben> vervollstaendigt = new HashMap<>();

	private Zusammenfuehrung(List<Bestandsbuchung> buchungen, Dublettenabgleich.Ergebnis abgleich) {
		this.buchungen = buchungen;
		this.abgleich = abgleich;
	}

	static Ergebnis zusammenfuehren(List<Bestandsbuchung> buchungen, List<Vorschaudatei> dateien,
			Dublettenabgleich.Ergebnis abgleich, Dateiauswahlen.Ergebnis auswahlen) {
		Zusammenfuehrung schritt = new Zusammenfuehrung(buchungen, abgleich);
		for (int stelle : abgleich.rangfolge()) {
			List<Vorschaudatei.Zeile> zeilen = dateien.get(stelle).zeilen();
			if (auswahlen.ausgelassen(stelle)) {
				schritt.schonVorhanden += zeilen.size();
				schritt.ausgelasseneErgaenzen(stelle, zeilen);
				continue;
			}
			for (int position = 0; position < zeilen.size(); position++) {
				schritt.zeile(new Dublettenabgleich.Stelle(stelle, position), zeilen.get(position),
						auswahlen.einzelauswahl(stelle, position));
			}
		}
		return schritt.ergebnis();
	}

	private void zeile(Dublettenabgleich.Stelle stelle, Vorschaudatei.Zeile zeile, Dublettenauswahl auswahl) {
		Optional<Dublettenabgleich.Dublette> dublette = abgleich.zu(stelle.datei(), stelle.position());
		if (dublette.isPresent() && auswahl == Dublettenauswahl.ZUSAMMENFUEHREN) {
			schonVorhanden++;
			mitGegenstueck(stelle.datei(), zeile, dublette.get());
			return;
		}
		dublette.map(d -> d.gegenstueck().buchung())
				.filter(buchung -> buchungen.get(buchung).herkunft() == Buchungsherkunft.VON_HAND)
				.ifPresent(beideBehalten::add);
		kontobuchungen.add(new Kontobuchung(zeile.datum(), zeile.betrag(), Buchungsherkunft.IMPORT));
		neueJeStelle.put(stelle, neueZeilen.size());
		neueZeilen.add(Vorschauberechnung.auszugsbuchung(zeile));
		neueInDateien.add(new ArrayList<>(List.of(stelle.datei())));
	}

	/** Eine ausgelassene Datei steht in keinem Auszug, ergänzt aber die Angaben der Bank (#412). */
	private void ausgelasseneErgaenzen(int datei, List<Vorschaudatei.Zeile> zeilen) {
		for (int position = 0; position < zeilen.size(); position++) {
			Optional<Dublettenabgleich.Dublette> dublette = abgleich.zu(datei, position);
			if (dublette.isPresent() && dublette.get().treffer() == Treffer.EINDEUTIG) {
				ergaenzen(dublette.get(), zeilen.get(position).bankangaben());
			}
		}
	}

	/**
	 * Eine Buchung, die in diesem Import entsteht, ergänzt die Zeile (#412); eine schon aus einem Auszug vorhandene
	 * vervollständigt sie nur bei einem eindeutigen Treffer (#413), eine Buchung von Hand nie.
	 */
	private void ergaenzen(Dublettenabgleich.Dublette dublette, Bankangaben bankangaben) {
		Dublettenabgleich.Gegenstueck gegenstueck = dublette.gegenstueck();
		Integer buchung = gegenstueck.buchung();
		if (buchung == null) {
			Integer neu = neueJeStelle.get(Objects.requireNonNull(gegenstueck.zeile()));
			if (neu != null) {
				neueZeilen.set(neu, neueZeilen.get(neu).ergaenzt(bankangaben));
			}
			return;
		}
		Integer zusammenfuehrung = zusammenfuehrungJeBuchung.get(buchung);
		if (zusammenfuehrung != null) {
			Uebernahmeplan.Zusammenfuehrung bisher = zusammenfuehrungen.get(zusammenfuehrung);
			zusammenfuehrungen.set(zusammenfuehrung, new Uebernahmeplan.Zusammenfuehrung(bisher.buchung(),
					bisher.ausAuszug().ergaenzt(bankangaben), bisher.datei()));
		}
		else if (dublette.treffer() == Treffer.EINDEUTIG
				&& buchungen.get(buchung).herkunft() == Buchungsherkunft.IMPORT) {
			vervollstaendigt.merge(buchung, buchungen.get(buchung).bankangaben().ergaenzt(bankangaben),
					Bankangaben::ergaenzt);
		}
	}

	private void mitGegenstueck(int datei, Vorschaudatei.Zeile zeile, Dublettenabgleich.Dublette dublette) {
		Dublettenabgleich.Gegenstueck gegenstueck = dublette.gegenstueck();
		Integer buchung = gegenstueck.buchung();
		if (buchung == null) {
			// Das Gegenstück ist eine Zeile einer Datei weiter vorne ohne Treffer, also eine neue Buchung.
			Integer neu = neueJeStelle.get(Objects.requireNonNull(gegenstueck.zeile()));
			Objects.requireNonNull(neu, "A matching line of an earlier file is a new booking.");
			neueInDateien.get(neu).add(datei);
			ergaenzen(dublette, zeile.bankangaben());
		}
		else if (buchungen.get(buchung).herkunft() == Buchungsherkunft.VON_HAND
				&& !zusammengefuehrt.containsKey(buchung)) {
			zusammengefuehrt.put(buchung, zeile.datum());
			zusammenfuehrungJeBuchung.put(buchung, zusammenfuehrungen.size());
			zusammenfuehrungen.add(new Uebernahmeplan.Zusammenfuehrung(buchungen.get(buchung).id(),
					Vorschauberechnung.auszugsbuchung(zeile), datei));
		}
		else {
			ergaenzen(dublette, zeile.bankangaben());
			zuordnungen.add(new Uebernahmeplan.Zuordnung(buchungen.get(buchung).id(), datei));
		}
	}

	private Ergebnis ergebnis() {
		List<Uebernahmeplan.NeueBuchung> neue = new ArrayList<>();
		for (int neu = 0; neu < neueZeilen.size(); neu++) {
			neue.add(new Uebernahmeplan.NeueBuchung(neueZeilen.get(neu), neueInDateien.get(neu)));
		}
		List<Uebernahmeplan.Vervollstaendigung> vervollstaendigungen = new ArrayList<>();
		vervollstaendigt.entrySet().stream()
				.filter(eintrag -> !eintrag.getValue().equals(buchungen.get(eintrag.getKey()).bankangaben()))
				.sorted(Map.Entry.comparingByKey())
				.forEach(eintrag -> vervollstaendigungen.add(new Uebernahmeplan.Vervollstaendigung(
						buchungen.get(eintrag.getKey()).id(), eintrag.getValue())));
		return new Ergebnis(neue, kontobuchungen, schonVorhanden, zusammengefuehrt, beideBehalten, zusammenfuehrungen,
				zuordnungen, vervollstaendigungen);
	}

}
