package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importabfrage;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importstand;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Offener Import und Anzahl der Importe je Bankkonto, für dessen Antworten und Sperren; eine Abfrage für alle Konten.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class Kontoimporte implements Importabfrage {

	private final KontoimportRepository repository;

	Kontoimporte(KontoimportRepository repository) {
		this.repository = repository;
	}

	@Override
	public Map<UUID, Importstand> stand(Collection<UUID> bankkontoIds) {
		if (bankkontoIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<Importzeile>> jeKonto = repository.findZeilen(bankkontoIds).stream()
				.collect(Collectors.groupingBy(Importzeile::bankkontoId));
		Map<UUID, Importstand> staende = new HashMap<>();
		jeKonto.forEach((bankkontoId, zeilen) -> staende.put(bankkontoId, new Importstand(zeilen.stream()
				.filter(zeile -> zeile.zustand().offen())
				.findFirst()
				.map(zeile -> new Importstand.OffenerImport(zeile.id(), zeile.zustand()))
				.orElse(null), zeilen.size())));
		return staende;
	}

}
