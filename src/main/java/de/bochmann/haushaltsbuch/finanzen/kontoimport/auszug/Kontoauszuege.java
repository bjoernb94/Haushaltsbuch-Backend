package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Die gelesenen Auszüge der Dateien eines Kontoimports: speichern für den Job, der liest; lesen für Vorschau und
 * Übernahme (#323, #325). Läuft in der Transaktion des Aufrufers, der den Import geprüft hat.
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

}
