package de.bochmann.haushaltsbuch.nutzer.konto;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface NutzerRepository extends JpaRepository<Nutzer, UUID> {

	/** Sperrt die Zeile bis zum Ende der Transaktion, damit zwei Anfragen desselben Nutzers nacheinander laufen. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select n from Nutzer n where n.id = :id")
	Optional<Nutzer> findByIdGesperrt(UUID id);

}
