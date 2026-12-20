package de.bochmann.haushaltsbuch.nutzer.export;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DatenexportRepository extends JpaRepository<Datenexport, UUID> {

	/** Die Nutzer mit fälligem Auftrag, der älteste zuerst. */
	@Query("""
			select e.nutzerId from Datenexport e
			where e.status = de.bochmann.haushaltsbuch.nutzer.export.Exportstatus.OFFEN and e.naechsterVersuchAm <= :jetzt
			order by e.angefordertAm""")
	List<UUID> findFaellige(Instant jetzt);

	/** Sperrt die Zeile bis zum Ende der Transaktion. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Datenexport e where e.nutzerId = :nutzerId")
	Optional<Datenexport> findByIdGesperrt(UUID nutzerId);

}
