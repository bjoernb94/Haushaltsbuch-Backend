package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Wie {@link KontoimportRepository}: nur über den Import, dessen Zugriff der Aufrufer geprüft hat, oder über den ganzen
 * Haushalt.
 */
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

	/** Über die offenen Importe des Haushalts; übernommene haben keinen Inhalt mehr. */
	@Query("select coalesce(sum(d.groesse), 0) from KontoimportDatei d, Kontoimport k"
			+ " where k.id = d.kontoimportId and k.zustand <> :uebernommen")
	long sumGroesseOffener(Importzustand uebernommen);

	default long sumGroesseOffener() {
		return sumGroesseOffener(Importzustand.UEBERNOMMEN);
	}

}
