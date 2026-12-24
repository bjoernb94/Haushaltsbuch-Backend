package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/** Der Haushalt mit seinen Komponenten für den Datenexport, ohne die Mitglieder. */
@Component
class HaushaltExport implements Exportquelle {

	private static final Beschreibung BESCHREIBUNG = new Beschreibung(
			"dein Haushalt mit Währung und gebuchten Komponenten (mehrere durch Semikolon getrennt)",
			"your household with its currency and components (separated by semicolons)");

	private final HaushaltRepository haushaltRepository;

	HaushaltExport(HaushaltRepository haushaltRepository) {
		this.haushaltRepository = haushaltRepository;
	}

	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		// Arrays.asList statt List.of: Werte dürfen fehlen.
		List<List<Object>> zeilen = haushaltRepository.findById(haushaltId).stream()
				.map(haushalt -> Arrays.<Object>asList(haushalt.getId(), haushalt.getName(), haushalt.getWaehrung(),
						haushalt.getKomponenten().stream().sorted().map(Enum::name).collect(Collectors.joining(";")),
						haushalt.getAngelegtAm()))
				.toList();
		return List.of(new Exportdatei("haushalt", BESCHREIBUNG,
				List.of("id", "name", "waehrung", "komponenten", "angelegt_am"), zeilen));
	}

}
