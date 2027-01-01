package de.bochmann.haushaltsbuch.kategorien;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

/** Hibernate filtert alle Abfragen auf den aktuellen Haushalt ({@code FachEntity}). */
interface KategorieRepository extends JpaRepository<Kategorie, UUID> {

	/**
	 * Wie {@code findById}, die Zeile mit gemeinsamer Sperre ({@code FOR SHARE}) bis zum Ende der Transaktion: Wer
	 * eine Kategorie zuordnet, hält sie so, bis die Zuordnung gespeichert ist; ein gleichzeitiges Löschen (#34) wartet.
	 * Zuordnen darf gleichzeitig, wer will.
	 */
	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("select k from Kategorie k where k.id = :id")
	Optional<Kategorie> findGesperrt(UUID id);

	/**
	 * Löscht den ganzen Katalog des Haushalts. Der Haushalt steht ausdrücklich in der Bedingung, zusätzlich zum Filter
	 * von Hibernate.
	 */
	@Modifying
	@Query("delete from Kategorie k where k.haushaltId = :haushaltId")
	int deleteAllByHaushalt(UUID haushaltId);

}
