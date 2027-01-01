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
	 * eine Kategorie zuordnet oder als Ersatz beim Löschen wählt, hält sie so, bis das gespeichert ist; ein
	 * gleichzeitiges Ändern oder Löschen ({@link #findZumAendern}) wartet. Zuordnen darf gleichzeitig, wer will.
	 */
	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("select k from Kategorie k where k.id = :id")
	Optional<Kategorie> findGesperrt(UUID id);

	/**
	 * Wie {@code findById}, die Zeile exklusiv gesperrt ({@code FOR UPDATE}) bis zum Ende der Transaktion, zum Ändern
	 * und Löschen: Wer die Kategorie gleichzeitig zuordnet ({@link #findGesperrt}), wartet, bis die Änderung
	 * gespeichert ist, und sieht danach die neue Verwendung oder keine Kategorie mehr. Umgekehrt zählen Ändern und
	 * Löschen die Zuordnungen erst, wenn sie gespeichert sind (KT-5, KT-9).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select k from Kategorie k where k.id = :id")
	Optional<Kategorie> findZumAendern(UUID id);

	/**
	 * Ob der Haushalt den Namen schon hat, ohne Groß- und Kleinschreibung wie der Index
	 * {@code kategorie_name_eindeutig}.
	 */
	@Query("select count(k) > 0 from Kategorie k where lower(k.name) = lower(:name)")
	boolean nameVergeben(String name);

	/** Wie {@link #nameVergeben}, ohne die Kategorie selbst. */
	@Query("select count(k) > 0 from Kategorie k where lower(k.name) = lower(:name) and k.id <> :id")
	boolean nameVergebenAusser(String name, UUID id);

	/**
	 * Löscht den ganzen Katalog des Haushalts. Der Haushalt steht ausdrücklich in der Bedingung, zusätzlich zum Filter
	 * von Hibernate.
	 */
	@Modifying
	@Query("delete from Kategorie k where k.haushaltId = :haushaltId")
	int deleteAllByHaushalt(UUID haushaltId);

}
