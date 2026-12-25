package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Hibernate filtert alle Abfragen auf den aktuellen Haushalt ({@code FachEntity}). Bewusst kein {@code JpaRepository}:
 * Buchungen gibt es nur über ihr Konto, und ob der Nutzer das sehen darf, prüft vorher
 * {@code finanzen.bankkonto.Bankkonten}.
 */
interface BuchungRepository extends Repository<Buchung, UUID> {

	Buchung save(Buchung buchung);

	void delete(Buchung buchung);

	Optional<Buchung> findByIdAndBankkontoId(UUID id, UUID bankkontoId);

	boolean existsByBankkontoId(UUID bankkontoId);

	@Query("select new de.bochmann.haushaltsbuch.finanzen.buchung.Buchungszeile(b.id, b.bankkontoId, b.datum,"
			+ " b.betrag, b.herkunft) from Buchung b where b.bankkontoId in :bankkontoIds")
	List<Buchungszeile> findZeilen(Collection<UUID> bankkontoIds);

	@Query("select b from Buchung b where b.bankkontoId in :bankkontoIds"
			+ " order by b.bankkontoId, b.datum, b.angelegtAm, b.id")
	List<Buchung> findFuerExport(Collection<UUID> bankkontoIds);

}
