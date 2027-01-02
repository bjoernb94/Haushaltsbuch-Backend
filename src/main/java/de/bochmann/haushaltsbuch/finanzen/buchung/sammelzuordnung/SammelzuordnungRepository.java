package de.bochmann.haushaltsbuch.finanzen.buchung.sammelzuordnung;

import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

/** Hibernate filtert auf den aktuellen Haushalt ({@code FachEntity}); das Konto prüft vorher der Service. */
interface SammelzuordnungRepository extends Repository<Sammelzuordnung, UUID> {

	Sammelzuordnung save(Sammelzuordnung zuordnung);

	void delete(Sammelzuordnung zuordnung);

	/** Schreibt das Löschen der vorigen, bevor die neue eingefügt wird: höchstens eine je Konto. */
	void flush();

	Optional<Sammelzuordnung> findByBankkontoId(UUID bankkontoId);

	Optional<Sammelzuordnung> findByIdAndBankkontoId(UUID id, UUID bankkontoId);

}
