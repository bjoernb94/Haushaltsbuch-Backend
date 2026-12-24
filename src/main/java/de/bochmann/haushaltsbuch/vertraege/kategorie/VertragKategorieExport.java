package de.bochmann.haushaltsbuch.vertraege.kategorie;

import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Die Vertragskategorien für den Datenexport, auch die Standardkategorien, auf die Verträge verweisen. */
@Component
class VertragKategorieExport implements Exportquelle {

	private static final Beschreibung BESCHREIBUNG = new Beschreibung(
			"Kategorien der Verträge: vorgegebene mit schluessel, eigene mit name",
			"contract categories: predefined ones have a schluessel (key), your own a name");

	private final VertragKategorieRepository repository;

	VertragKategorieExport(VertragKategorieRepository repository) {
		this.repository = repository;
	}

	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		List<List<Object>> zeilen = repository.findVerwendbare(haushaltId).stream()
				.map(kategorie -> Arrays.<Object>asList(kategorie.getId(), kategorie.getSchluessel(),
						kategorie.getName()))
				.toList();
		return List.of(new Exportdatei("kategorien", BESCHREIBUNG, List.of("id", "schluessel", "name"), zeilen));
	}

}
