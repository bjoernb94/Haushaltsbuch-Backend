package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Die gelesenen Auszüge der Dateien eines Kontoimports: speichern für den Job, der liest; lesen für Vorschau und
 * Übernahme (#325). Läuft in der Transaktion des Aufrufers, der den Import oder das Konto geprüft hat.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Kontoauszuege {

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

	/**
	 * Zeitraum und Salden der Auszüge aus übernommenen Importen eines Kontos, für die Berechnung des Kontostands.
	 * Auszüge ohne Zeitraum (ohne Buchungen) fehlen. Ein eingegebener Endsaldo (KS-13) kommt mit der Übernahme
	 * (#325).
	 */
	public List<Auszug> uebernommene(UUID bankkontoId) {
		return repository.findSalden(bankkontoId, Importzustand.UEBERNOMMEN).stream()
				.map(zeitraum -> new Auszug(zeitraum.datei(), zeitraum.von(), zeitraum.bis(), zeitraum.anfangssaldo(),
						zeitraum.endsaldo(), false))
				.toList();
	}

}
