package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

/** Nur für die Datei, deren Import der Aufrufer schon geladen hat. */
public interface DateiinhaltRepository extends Repository<Dateiinhalt, UUID> {

	Dateiinhalt save(Dateiinhalt inhalt);

	void delete(Dateiinhalt inhalt);

	Optional<Dateiinhalt> findByDateiId(UUID dateiId);

}
