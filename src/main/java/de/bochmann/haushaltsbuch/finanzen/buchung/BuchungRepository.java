package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Hibernate filtert alle Abfragen auf den aktuellen Haushalt ({@code FachEntity}). Bewusst kein {@code JpaRepository}:
 * Buchungen gibt es nur über ihr Konto, und ob der Nutzer das sehen darf, prüft vorher
 * {@code finanzen.bankkonto.Bankkonten}.
 */
public interface BuchungRepository extends Repository<Buchung, UUID> {

	Buchung save(Buchung buchung);

	void delete(Buchung buchung);

	/** Schreibt Änderungen, damit die Antwort die neue {@code version} hat, wenn der Buchungsstand nicht steigt. */
	void flush();

	Optional<Buchung> findByIdAndBankkontoId(UUID id, UUID bankkontoId);

	boolean existsByBankkontoId(UUID bankkontoId);

	List<Buchung> findByBankkontoIdAndIdIn(UUID bankkontoId, Collection<UUID> ids);

	@Query("select new de.bochmann.haushaltsbuch.finanzen.buchung.Buchungszeile(b.id, b.bankkontoId, b.datum,"
			+ " b.betrag, b.herkunft) from Buchung b where b.bankkontoId in :bankkontoIds")
	List<Buchungszeile> findZeilen(Collection<UUID> bankkontoIds);

	/** In der Reihenfolge, in der sie angelegt wurden. */
	@Query("select new de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung(b.id, b.datum, b.betrag, b.herkunft,"
			+ " b.name, b.nameLautBank, b.verwendungszweck, b.bankangaben) from Buchung b"
			+ " where b.bankkontoId = :bankkontoId order by b.angelegtAm, b.id")
	List<Bestandsbuchung> findBestand(UUID bankkontoId);

	/** Neueste zuerst, bei gleichem Tag die zuletzt angelegte. */
	@Query("select b from Buchung b where b.bankkontoId = :bankkontoId and b.datum between :von and :bis"
			+ " order by b.datum desc, b.angelegtAm desc, b.id desc")
	List<Buchung> findImZeitraum(UUID bankkontoId, LocalDate von, LocalDate bis);

	/**
	 * Die ersten {@code limit} Treffer einer {@link Buchungssuche}, mit einem {@link Kategoriefilter} nur die, die auch
	 * zu ihm passen; sortiert wie {@link #findImZeitraum}. Betrag und Datum werden als Text verglichen, wie PostgreSQL
	 * sie schreibt: {@code 420.00} und {@code 2026-12-18}.
	 */
	@Query("select b from Buchung b where b.bankkontoId = :bankkontoId and ("
			+ " (:mitText = true and (lower(b.name) like :text escape '!' or lower(b.nameLautBank) like :text escape '!'"
			+ "   or lower(b.verwendungszweck) like :text escape '!'))"
			+ " or (:mitBetrag = true and cast(abs(b.betrag) as String) like :betrag)"
			+ " or (:mitDatum = true and cast(b.datum as String) like :datum))"
			+ " and (:alleKategorien = true or (:ohneKategorie = true and b.kategorieId is null)"
			+ "   or b.kategorieId = :kategorieId)"
			+ " order by b.datum desc, b.angelegtAm desc, b.id desc")
	List<Buchung> findTreffer(UUID bankkontoId, boolean mitText, String text, boolean mitBetrag, String betrag,
			boolean mitDatum, String datum, boolean alleKategorien, boolean ohneKategorie, UUID kategorieId,
			Limit limit);

	/** @param filter {@code null} ohne Filter nach Kategorie */
	default List<Buchung> findTreffer(UUID bankkontoId, Buchungssuche suche, @Nullable Kategoriefilter filter,
			Limit limit) {
		UUID kategorieId = filter == null ? null : filter.kategorieId();
		return findTreffer(bankkontoId, suche.text() != null, suche.textmuster(), suche.betrag() != null,
				suche.betragsmuster(), suche.datum() != null, suche.datumsmuster(), filter == null,
				filter != null && filter.ohneKategorie(), kategorieId == null ? Kategoriefilter.KEINE : kategorieId,
				limit);
	}

	/** Die ersten {@code limit} offenen Buchungen eines Kontos, sortiert wie {@link #findImZeitraum}. */
	@Query("select b from Buchung b where b.bankkontoId = :bankkontoId and b.kategorieId is null"
			+ " order by b.datum desc, b.angelegtAm desc, b.id desc")
	List<Buchung> findOffene(UUID bankkontoId, Limit limit);

	@Query("select new de.bochmann.haushaltsbuch.finanzen.buchung.Kategoriezeile(b.datum, b.kategorieId) from Buchung b"
			+ " where b.bankkontoId = :bankkontoId")
	List<Kategoriezeile> findKategoriezeilen(UUID bankkontoId);

	/** Die Buchungen, die in einem der Auszüge stehen, mit allen ihren Auszügen. */
	@Query("select distinct b from Buchung b join fetch b.kontoauszuege where b.bankkontoId = :bankkontoId and b.id in"
			+ " (select i.id from Buchung i join i.kontoauszuege a where i.bankkontoId = :bankkontoId"
			+ " and a in :kontoauszugIds)")
	List<Buchung> findInAuszuegen(UUID bankkontoId, Collection<UUID> kontoauszugIds);

	/** Wie viele Buchungen in einem der Auszüge stehen; eine in mehreren zählt einmal. */
	@Query("select count(distinct b.id) from Buchung b join b.kontoauszuege a where b.bankkontoId = :bankkontoId"
			+ " and a in :kontoauszugIds")
	long countInAuszuegen(UUID bankkontoId, Collection<UUID> kontoauszugIds);

	@Query("select b from Buchung b where b.bankkontoId in :bankkontoIds"
			+ " order by b.bankkontoId, b.datum, b.angelegtAm, b.id")
	List<Buchung> findFuerExport(Collection<UUID> bankkontoIds);

	/**
	 * Je Kategorie und Konto die Anzahl der Buchungen, in allen Konten des Haushalts; für {@link BuchungKategorienutzung},
	 * die nach Sichtbarkeit trennt.
	 */
	@Query("select b.kategorieId as kategorieId, b.bankkontoId as bankkontoId, count(b) as anzahl from Buchung b"
			+ " where b.kategorieId is not null group by b.kategorieId, b.bankkontoId")
	List<Kategorieanzahl> anzahlJeKategorieUndKonto();

	/** Die Buchungen mit dieser Kategorie in allen Konten des Haushalts, für {@link BuchungKategorieErsetzung}. */
	List<Buchung> findAllByKategorieId(UUID kategorieId);

	/** Eine Zeile von {@link #anzahlJeKategorieUndKonto}. */
	interface Kategorieanzahl {

		UUID getKategorieId();

		UUID getBankkontoId();

		long getAnzahl();

	}

}
