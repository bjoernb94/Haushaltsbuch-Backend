package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Der Kategorienkatalog des Haushalts für den Datenexport, in der Reihenfolge des Katalogs. */
@Component
class KategorieExport implements Exportquelle {

	private static final Beschreibung BESCHREIBUNG = new Beschreibung(
			"Kategorien deines Haushalts: vorgegebene mit schluessel, eigene mit name; art: AUSGABE, EINNAHME oder"
					+ " UMBUCHUNG",
			"categories of your household: predefined ones have a schluessel (key), your own a name; art (type):"
					+ " AUSGABE (expense), EINNAHME (income) or UMBUCHUNG (transfer)");

	private final KategorieRepository repository;

	KategorieExport(KategorieRepository repository) {
		this.repository = repository;
	}

	/** {@code findAll} filtert Hibernate auf den Haushalt. */
	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		List<List<Object>> zeilen = repository.findAll().stream()
				.sorted(Kategorie.REIHENFOLGE)
				.map(kategorie -> Arrays.<Object>asList(kategorie.getId(), kategorie.getSchluessel(),
						kategorie.getName(), kategorie.getArt(), kategorie.isFuerBuchungen(),
						kategorie.isFuerVertraege(), kategorie.getFarbe(), kategorie.isAusgeblendet()))
				.toList();
		return List.of(new Exportdatei("kategorien", BESCHREIBUNG, List.of("id", "schluessel", "name", "art",
				"fuer_buchungen", "fuer_vertraege", "farbe", "ausgeblendet"), zeilen));
	}

}
