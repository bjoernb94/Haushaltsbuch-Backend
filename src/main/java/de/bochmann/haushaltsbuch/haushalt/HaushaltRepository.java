package de.bochmann.haushaltsbuch.haushalt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

interface HaushaltRepository extends JpaRepository<Haushalt, UUID> {

	@Query("select h from Haushalt h join h.mitglieder m where m = :nutzerId")
	Optional<Haushalt> findByMitglied(UUID nutzerId);

}
