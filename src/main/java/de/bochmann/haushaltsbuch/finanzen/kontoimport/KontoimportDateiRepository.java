package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Wie {@link KontoimportRepository}: nur über den Import, dessen Zugriff der Aufrufer geprüft hat. */
public interface KontoimportDateiRepository extends Repository<KontoimportDatei, UUID> {

	KontoimportDatei save(KontoimportDatei datei);

	/** Der Inhalt und ein Auszug gehen per Kaskade mit. */
	void delete(KontoimportDatei datei);

	Optional<KontoimportDatei> findByIdAndKontoimportId(UUID id, UUID kontoimportId);

	/** In der Reihenfolge des Hochladens. */
	@Query("select d from KontoimportDatei d where d.kontoimportId = :kontoimportId order by d.angelegtAm, d.id")
	List<KontoimportDatei> findByKontoimport(UUID kontoimportId);

	@Query("select coalesce(sum(d.groesse), 0) from KontoimportDatei d where d.kontoimportId = :kontoimportId")
	long sumGroesse(UUID kontoimportId);

}
