package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Auszugsbuchung;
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
	 */
	record Ergebnis(List<Uebernahmeplan.NeueBuchung> neue, List<Kontobuchung> kontobuchungen, int schonVorhanden,
			Map<Integer, LocalDate> zusammengefuehrt, Set<Integer> beideBehalten,
			List<Uebernahmeplan.Zusammenfuehrung> zusammenfuehrungen, List<Uebernahmeplan.Zuordnung> zuordnungen) {

		Ergebnis {
			neue = List.copyOf(neue);
			kontobuchungen = List.copyOf(kontobuchungen);
			zusammengefuehrt = Map.copyOf(zusammengefuehrt);
			beideBehalten = Set.copyOf(beideBehalten);
			zusammenfuehrungen = List.copyOf(zusammenfuehrungen);
			zuordnungen = List.copyOf(zuordnungen);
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

	private final List<Uebernahmeplan.Zuordnung> zuordnungen = new ArrayList<>();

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
			mitGegenstueck(stelle.datei(), zeile, dublette.get().gegenstueck());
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

	private void mitGegenstueck(int datei, Vorschaudatei.Zeile zeile, Dublettenabgleich.Gegenstueck gegenstueck) {
		Integer buchung = gegenstueck.buchung();
		if (buchung == null) {
			// Das Gegenstück ist eine Zeile einer Datei weiter vorne ohne Treffer, also eine neue Buchung.
			Integer neu = neueJeStelle.get(Objects.requireNonNull(gegenstueck.zeile()));
			Objects.requireNonNull(neu, "A matching line of an earlier file is a new booking.");
			neueInDateien.get(neu).add(datei);
		}
		else if (buchungen.get(buchung).herkunft() == Buchungsherkunft.VON_HAND
				&& !zusammengefuehrt.containsKey(buchung)) {
			zusammengefuehrt.put(buchung, zeile.datum());
			zusammenfuehrungen.add(new Uebernahmeplan.Zusammenfuehrung(buchungen.get(buchung).id(),
					Vorschauberechnung.auszugsbuchung(zeile), datei));
		}
		else {
			zuordnungen.add(new Uebernahmeplan.Zuordnung(buchungen.get(buchung).id(), datei));
		}
	}

	private Ergebnis ergebnis() {
		List<Uebernahmeplan.NeueBuchung> neue = new ArrayList<>();
		for (int neu = 0; neu < neueZeilen.size(); neu++) {
			neue.add(new Uebernahmeplan.NeueBuchung(neueZeilen.get(neu), neueInDateien.get(neu)));
		}
		return new Ergebnis(neue, kontobuchungen, schonVorhanden, zusammengefuehrt, beideBehalten, zusammenfuehrungen,
				zuordnungen);
	}

}
