package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Nur über die Datei oder das Konto, deren Zugriff der Aufrufer geprüft hat. */
interface KontoauszugRepository extends Repository<Kontoauszug, UUID> {

	Kontoauszug save(Kontoauszug kontoauszug);

	Optional<Kontoauszug> findByDateiId(UUID dateiId);

	List<Kontoauszug> findByDateiIdIn(Collection<UUID> dateiIds);

	/** Auszüge mit Zeitraum aus den Importen eines Kontos im Zustand {@code zustand}. */
	@Query("select new de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Auszugssalden("
			+ "d.name, a.von, a.bis, a.anfangssaldo, a.endsaldo)"
			+ " from Kontoauszug a, KontoimportDatei d, Kontoimport k"
			+ " where a.dateiId = d.id and d.kontoimportId = k.id and k.bankkontoId = :bankkontoId"
			+ " and k.zustand = :zustand and a.von is not null")
	List<Auszugssalden> findSalden(UUID bankkontoId, Importzustand zustand);

}
