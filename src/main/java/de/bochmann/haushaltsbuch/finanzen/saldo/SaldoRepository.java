package de.bochmann.haushaltsbuch.finanzen.saldo;

import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Nur über das Konto, dessen Zugriff der Aufrufer geprüft hat ({@link Kontosalden}). */
interface SaldoRepository extends Repository<Saldo, UUID> {

	Saldo save(Saldo saldo);

	void delete(Saldo saldo);

	boolean existsByBankkontoId(UUID bankkontoId);

	List<Saldo> findByBankkontoId(UUID bankkontoId);

	/** Der Kontostand vor der ersten Buchung (BE-6). */
	Optional<Saldo> findByBankkontoIdAndKontoauszugIdIsNull(UUID bankkontoId);

	List<Saldo> findByBankkontoIdInOrderByBankkontoIdAscDatumAscIdAsc(Collection<UUID> bankkontoIds);

}
