package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.finanzen.saldo.Auszugsabfrage;
import de.bochmann.haushaltsbuch.finanzen.saldo.UebernommenerAuszug;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Die gelesenen Auszüge der Dateien eines Kontoimports: speichern für den Job, der liest; lesen für Vorschau und
 * Übernahme; die übernommenen für die Berechnung des Kontostands ({@link Auszugsabfrage}). Läuft in der Transaktion
 * des Aufrufers, der den Import oder das Konto geprüft hat.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Kontoauszuege implements Auszugsabfrage {

	private final KontoauszugRepository repository;

	Kontoauszuege(KontoauszugRepository repository) {
		this.repository = repository;
	}

	/** Zu einer gelesenen Datei; eine Datei hat höchstens einen Auszug. */
	public void speichern(UUID dateiId, GelesenerAuszug auszug) {
		repository.save(new Kontoauszug(dateiId, auszug));
	}

	/** Die Auszüge der Dateien mit ihren Buchungen, je Datei; Dateien ohne Auszug fehlen. */
	public Map<UUID, GelesenerAuszug> zuDateien(Collection<UUID> dateiIds) {
		if (dateiIds.isEmpty()) {
			return Map.of();
		}
		return repository.findByDateiIdIn(dateiIds).stream()
				.collect(Collectors.toMap(Kontoauszug::getDateiId, Kontoauszug::gelesen));
	}

	/** Die IDs der Auszüge der Dateien, je Datei; Dateien ohne Auszug fehlen. */
	public Map<UUID, UUID> idsZuDateien(Collection<UUID> dateiIds) {
		if (dateiIds.isEmpty()) {
			return Map.of();
		}
		return repository.findByDateiIdIn(dateiIds).stream()
				.collect(Collectors.toMap(Kontoauszug::getDateiId, Kontoauszug::getId));
	}

	/**
	 * Bei der Übernahme: Der Auszug behält nur den Zeitraum, mit dem die Vorschau gerechnet hat; Buchungen und Salden
	 * stehen danach am Konto.
	 */
	public void uebernehmen(UUID dateiId, LocalDate von, LocalDate bis) {
		repository.findByDateiId(dateiId)
				.orElseThrow(() -> new IllegalStateException("File %s has no statement.".formatted(dateiId)))
				.uebernehmen(von, bis);
	}

	/** Bei der Übernahme der Auszug einer Datei, die nicht zählt, z.&nbsp;B. einer ausgelassenen (PR-11). */
	public void verwerfen(UUID dateiId) {
		repository.findByDateiId(dateiId).ifPresent(repository::delete);
	}

	/** Die IDs der Auszüge eines Imports, beim übernommenen die, die im Konto zählen. */
	public Set<UUID> idsZuImport(UUID kontoimportId) {
		return Set.copyOf(repository.findIdsZuImport(kontoimportId));
	}

	/** Die Auszüge der übernommenen Importe eines Kontos, nach Import und Zeitraum (IL-1). */
	public List<ImportierterAuszug> importierte(UUID bankkontoId) {
		return repository.findImportierte(bankkontoId, Importzustand.UEBERNOMMEN);
	}

	@Override
	public List<UebernommenerAuszug> uebernommene(Collection<UUID> bankkontoIds) {
		if (bankkontoIds.isEmpty()) {
			return List.of();
		}
		return repository.findZeitraeume(bankkontoIds, Importzustand.UEBERNOMMEN);
	}

}
