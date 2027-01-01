package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.kategorien.Kategorienutzung;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Wie viele Verträge jede Kategorie nutzen. Verträge sieht jedes Mitglied des Haushalts, es zählen also alle, auch
 * beendete und gekündigte.
 */
@Component
class VertragKategorienutzung implements Kategorienutzung {

	private final VertragRepository repository;

	VertragKategorienutzung(VertragRepository repository) {
		this.repository = repository;
	}

	@Override
	public Map<UUID, Nutzung> nutzung(UUID nutzerId) {
		return repository.anzahlJeKategorie().stream()
				.collect(Collectors.toMap(VertragRepository.Kategorieanzahl::getKategorieId,
						anzahl -> Nutzung.vertraege(anzahl.getAnzahl())));
	}

}
