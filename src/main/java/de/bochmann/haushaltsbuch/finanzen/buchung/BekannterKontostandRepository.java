package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Wie {@link BuchungRepository}: nur über das Konto, dessen Zugriff der Aufrufer geprüft hat. */
public interface BekannterKontostandRepository extends Repository<BekannterKontostand, UUID> {

	BekannterKontostand save(BekannterKontostand kontostand);

	void delete(BekannterKontostand kontostand);

	Optional<BekannterKontostand> findByBankkontoId(UUID bankkontoId);

	List<BekannterKontostand> findByBankkontoIdInOrderByBankkontoId(Collection<UUID> bankkontoIds);

}
