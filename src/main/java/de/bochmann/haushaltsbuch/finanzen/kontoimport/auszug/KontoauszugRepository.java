package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

/** Nur über die Datei, deren Import der Aufrufer geprüft hat. */
interface KontoauszugRepository extends Repository<Kontoauszug, UUID> {

	Kontoauszug save(Kontoauszug kontoauszug);

	Optional<Kontoauszug> findByDateiId(UUID dateiId);

}
