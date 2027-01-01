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

	/** Je Kategorie die Anzahl ihrer Verträge, für {@link VertragKategorienutzung}. */
	@Query("select v.kategorieId as kategorieId, count(v) as anzahl from Vertrag v group by v.kategorieId")
	List<Kategorieanzahl> anzahlJeKategorie();

	/** Die Verträge mit dieser Kategorie, für {@link VertragKategorieErsetzung}. */
	List<Vertrag> findAllByKategorieId(UUID kategorieId);

	/**
	 * Löscht alle Verträge des Haushalts mit ihren Kindtabellen (Kaskade in der Datenbank). Der Haushalt steht
	 * ausdrücklich in der Bedingung, zusätzlich zum Filter von Hibernate.
	 */
	@Modifying
	@Query("delete from Vertrag v where v.haushaltId = :haushaltId")
	int deleteAllByHaushalt(UUID haushaltId);

	/** Eine Zeile von {@link #anzahlJeKategorie}. */
	interface Kategorieanzahl {

		UUID getKategorieId();

		long getAnzahl();

	}

}
