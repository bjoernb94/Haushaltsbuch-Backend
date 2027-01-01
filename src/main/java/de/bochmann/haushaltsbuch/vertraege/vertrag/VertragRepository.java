package de.bochmann.haushaltsbuch.vertraege.vertrag;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

/** Hibernate filtert alle Abfragen auf den aktuellen Haushalt ({@code FachEntity}). */
public interface VertragRepository extends JpaRepository<Vertrag, UUID> {

	/** Mit Preisen, damit die Liste nicht je Vertrag nachlädt; die Kategorien holt die Ansicht gesammelt. */
	@Override
	@EntityGraph(attributePaths = "preise")
	List<Vertrag> findAll();

	/**
	 * Löscht alle Verträge des Haushalts mit ihren Kindtabellen (Kaskade in der Datenbank). Der Haushalt steht
	 * ausdrücklich in der Bedingung, zusätzlich zum Filter von Hibernate.
	 */
	@Modifying
	@Query("delete from Vertrag v where v.haushaltId = :haushaltId")
	int deleteAllByHaushalt(UUID haushaltId);

}
