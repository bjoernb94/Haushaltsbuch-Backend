package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.finanzen.saldo.UebernommenerAuszug;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Nur über die Datei oder das Konto, deren Zugriff der Aufrufer geprüft hat. */
interface KontoauszugRepository extends Repository<Kontoauszug, UUID> {

	Kontoauszug save(Kontoauszug kontoauszug);

	void delete(Kontoauszug kontoauszug);

	Optional<Kontoauszug> findByDateiId(UUID dateiId);

	List<Kontoauszug> findByDateiIdIn(Collection<UUID> dateiIds);

	/**
	 * Auszüge mit Zeitraum aus den Importen der Konten im Zustand {@code zustand}, nach Konto, Import, Zeitraum und
	 * Datei.
	 */
	@Query("select new de.bochmann.haushaltsbuch.finanzen.saldo.UebernommenerAuszug("
			+ "a.id, k.bankkontoId, d.name, a.von, a.bis, d.format)"
			+ " from Kontoauszug a, KontoimportDatei d, Kontoimport k"
			+ " where a.dateiId = d.id and d.kontoimportId = k.id and k.bankkontoId in :bankkontoIds"
			+ " and k.zustand = :zustand and a.von is not null"
			+ " order by k.bankkontoId, k.angelegtAm, k.id, a.von, a.bis, d.angelegtAm, d.id")
	List<UebernommenerAuszug> findZeitraeume(Collection<UUID> bankkontoIds, Importzustand zustand);

	/** Die IDs der Auszüge eines Imports. */
	@Query("select a.id from Kontoauszug a, KontoimportDatei d where a.dateiId = d.id"
			+ " and d.kontoimportId = :kontoimportId")
	Set<UUID> findIdsZuImport(UUID kontoimportId);

	/** Wie {@link #findZeitraeume} für ein Konto, mit dem Import. */
	@Query("select new de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.ImportierterAuszug("
			+ "a.id, k.id, d.name, a.von, a.bis)"
			+ " from Kontoauszug a, KontoimportDatei d, Kontoimport k"
			+ " where a.dateiId = d.id and d.kontoimportId = k.id and k.bankkontoId = :bankkontoId"
			+ " and k.zustand = :zustand and a.von is not null"
			+ " order by k.id, a.von, a.bis, d.angelegtAm, d.id")
	List<ImportierterAuszug> findImportierte(UUID bankkontoId, Importzustand zustand);

	/** Wie {@link #findZeitraeume}, mit dem Import. */
	@Query("select new de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Auszugsexport("
			+ "a.id, k.bankkontoId, k.id, d.name, a.von, a.bis, k.uebernommenAm)"
			+ " from Kontoauszug a, KontoimportDatei d, Kontoimport k"
			+ " where a.dateiId = d.id and d.kontoimportId = k.id and k.bankkontoId in :bankkontoIds"
			+ " and k.zustand = :zustand and a.von is not null"
			+ " order by k.bankkontoId, k.angelegtAm, k.id, a.von, a.bis, d.angelegtAm, d.id")
	List<Auszugsexport> findFuerExport(Collection<UUID> bankkontoIds, Importzustand zustand);

}
