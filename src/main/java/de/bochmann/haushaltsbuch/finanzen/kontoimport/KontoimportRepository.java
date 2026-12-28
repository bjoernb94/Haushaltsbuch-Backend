package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Hibernate filtert alle JPQL-Abfragen auf den aktuellen Haushalt ({@code FachEntity}); die nativen für die Jobs
 * nicht, sie laufen bewusst über alle Haushalte. Bewusst kein {@code JpaRepository}: Ob der Nutzer das Konto eines
 * Imports bearbeiten darf, prüft vorher {@code finanzen.bankkonto.Bankkonten}.
 */
public interface KontoimportRepository extends Repository<Kontoimport, UUID> {

	Kontoimport save(Kontoimport kontoimport);

	void delete(Kontoimport kontoimport);

	void flush();

	Optional<Kontoimport> findById(UUID id);

	/** Sperrt die Zeile bis zum Ende der Transaktion: Nutzer und Job ändern einen Import nacheinander. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select k from Kontoimport k where k.id = :id")
	Optional<Kontoimport> findGesperrt(UUID id);

	@Query("select count(k) > 0 from Kontoimport k where k.bankkontoId = :bankkontoId and k.zustand <> :uebernommen")
	boolean existsOffenen(UUID bankkontoId, Importzustand uebernommen);

	default boolean existsOffenen(UUID bankkontoId) {
		return existsOffenen(bankkontoId, Importzustand.UEBERNOMMEN);
	}

	/** Die übernommenen Importe eines Kontos, der neueste zuerst (IL-1). */
	@Query("select k from Kontoimport k where k.bankkontoId = :bankkontoId and k.zustand = :uebernommen"
			+ " order by k.uebernommenAm desc, k.id desc")
	List<Kontoimport> findUebernommene(UUID bankkontoId, Importzustand uebernommen);

	default List<Kontoimport> findUebernommene(UUID bankkontoId) {
		return findUebernommene(bankkontoId, Importzustand.UEBERNOMMEN);
	}

	@Query("select new de.bochmann.haushaltsbuch.finanzen.kontoimport.Importzeile(k.bankkontoId, k.id, k.zustand)"
			+ " from Kontoimport k where k.bankkontoId in :bankkontoIds")
	List<Importzeile> findZeilen(Collection<UUID> bankkontoIds);

	/** Für den Job, über alle Haushalte: Importe, die gelesen werden und fällig sind, die ältesten zuerst. */
	@Query(nativeQuery = true, value = """
			SELECT id, haushalt_id FROM kontoimport
			WHERE zustand = 'LESEN' AND (naechster_versuch_am IS NULL OR naechster_versuch_am <= :jetzt)
			ORDER BY letzte_aenderung_am, id""")
	List<Object[]> findFaellige(Instant jetzt);

	/**
	 * Für den Job, über alle Haushalte: löscht offene Importe, die seit {@code grenze} niemand geändert hat, mit
	 * Dateien und Auszügen (Kaskade).
	 */
	@Modifying
	@Query(nativeQuery = true, value = """
			DELETE FROM kontoimport WHERE zustand <> 'UEBERNOMMEN' AND letzte_aenderung_am < :grenze""")
	int deleteVerfallene(Instant grenze);

}
