package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Hibernate filtert alle Abfragen auf den aktuellen Haushalt ({@code FachEntity}). Bewusst kein {@code JpaRepository}:
 * Konten lesen lassen sich nur mit der Bedingung {@link #SICHTBAR}, also nie ein privates Konto eines anderen
 * Mitglieds. Gelesen wird über {@link SichtbareBankkonten}.
 */
public interface BankkontoRepository extends Repository<Bankkonto, UUID> {

	/** Eigene, gemeinsame und für den Haushalt freigegebene Konten (KA-8, KA-9). */
	String SICHTBAR = "(b.inhaber is null or b.inhaber = :nutzerId or b.sichtbarFuerHaushalt = true)";

	Bankkonto save(Bankkonto bankkonto);

	void delete(Bankkonto bankkonto);

	void flush();

	@Query("select b from Bankkonto b where " + SICHTBAR)
	List<Bankkonto> findSichtbare(UUID nutzerId);

	@Query("select b from Bankkonto b where b.id = :id and " + SICHTBAR)
	Optional<Bankkonto> findSichtbares(UUID id, UUID nutzerId);

	/** Wie {@link #findSichtbares}, die Zeile gesperrt bis zum Ende der Transaktion. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Bankkonto b where b.id = :id and " + SICHTBAR)
	Optional<Bankkonto> findSichtbaresGesperrt(UUID id, UUID nutzerId);

	/**
	 * Ohne die {@code version}, die nur Angaben des Kontos zählt. Schreibt vorher alle Änderungen und leert danach den
	 * Persistenzkontext: Das geladene Konto hätte sonst den alten Stand.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Bankkonto b set b.buchungsstand = b.buchungsstand + 1 where b.id = :id")
	int buchungsstandErhoehen(UUID id);

	/** Namen der anderen Banken, die in sichtbaren Konten vorkommen. */
	@Query("select distinct b.bankName from Bankkonto b where b.bankName is not null and " + SICHTBAR)
	List<String> findSichtbareBanknamen(UUID nutzerId);

	/** Auch gegen private Konten anderer Mitglieder (KA-10); verrät nur, dass es die IBAN gibt. */
	boolean existsByIban(String iban);

	/** Wie {@link #existsByIban}, ohne das Konto {@code id} selbst; beim Ändern. */
	boolean existsByIbanAndIdNot(String iban, UUID id);

	/**
	 * Löscht alle Konten des Haushalts. Der Haushalt steht ausdrücklich in der Bedingung, zusätzlich zum Filter von
	 * Hibernate.
	 */
	@Modifying
	@Query("delete from Bankkonto b where b.haushaltId = :haushaltId")
	int deleteAllByHaushalt(UUID haushaltId);

	/**
	 * Löscht alle Konten, deren Inhaber das Mitglied ist, private und sichtbare; gemeinsame bleiben. Der Haushalt steht
	 * ausdrücklich in der Bedingung, wie bei {@link #deleteAllByHaushalt}.
	 */
	@Modifying
	@Query("delete from Bankkonto b where b.haushaltId = :haushaltId and b.inhaber = :nutzerId")
	int deleteAllByHaushaltUndInhaber(UUID haushaltId, UUID nutzerId);

}
