package de.bochmann.haushaltsbuch.finanzen.saldo;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Fassade der Salden für Buchungen und Kontoimport (ADR 0052): lesen als {@link Salden}, wie die Berechnung sie nimmt,
 * und ändern, wie Buchen und Übernahme es brauchen. Wer ändert, hat das Konto gesperrt und erhöht danach den
 * Buchungsstand; jede Methode prüft nur, was die Salden selbst betrifft.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Kontosalden {

	private final SaldoRepository repository;

	private final Auszugsabfrage auszuege;

	Kontosalden(SaldoRepository repository, Auszugsabfrage auszuege) {
		this.repository = repository;
		this.auszuege = auszuege;
	}

	/** @param bankkontoId ein Konto des aktuellen Haushalts, das der Nutzer sieht; geprüft hat der Aufrufer */
	public Salden salden(UUID bankkontoId) {
		return salden(List.of(bankkontoId)).get(bankkontoId);
	}

	/** Je Konto, auch für eines ohne Salden ({@link Salden#KEINE}); geprüft wie bei {@link #salden(UUID)}. */
	public Map<UUID, Salden> salden(Collection<UUID> bankkontoIds) {
		if (bankkontoIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<UebernommenerAuszug>> auszuegeJeKonto = auszuege.uebernommene(bankkontoIds).stream()
				.collect(Collectors.groupingBy(UebernommenerAuszug::bankkontoId));
		Map<UUID, List<Saldo>> saldenJeKonto = repository
				.findByBankkontoIdInOrderByBankkontoIdAscDatumAscIdAsc(bankkontoIds).stream()
				.collect(Collectors.groupingBy(Saldo::getBankkontoId));
		Map<UUID, Salden> ergebnis = new HashMap<>();
		for (UUID id : bankkontoIds) {
			List<UebernommenerAuszug> auszuegeDesKontos = auszuegeJeKonto.getOrDefault(id, List.of());
			List<Saldo> saldenDesKontos = saldenJeKonto.getOrDefault(id, List.of());
			ergebnis.put(id, auszuegeDesKontos.isEmpty() && saldenDesKontos.isEmpty() ? Salden.KEINE
					: Salden.aus(auszuegeDesKontos, saldenDesKontos));
		}
		return ergebnis;
	}

	/**
	 * Die Salden, wie sie ohne diese Auszüge wären, für die Vorschau beim Löschen eines Imports (IL-6): Ihre Salden
	 * fallen weg, und ein eingegebener, den nur sie ersetzt haben, zählt wieder (KS-12).
	 *
	 * @param bankkontoId wie bei {@link #salden(UUID)}
	 * @param kontoauszugIds übernommene Auszüge des Kontos
	 */
	public Salden saldenOhne(UUID bankkontoId, Set<UUID> kontoauszugIds) {
		List<UebernommenerAuszug> uebrige = auszuege.uebernommene(List.of(bankkontoId)).stream()
				.filter(auszug -> !kontoauszugIds.contains(auszug.id()))
				.toList();
		return Salden.aus(uebrige, repository.findByBankkontoIdInOrderByBankkontoIdAscDatumAscIdAsc(
				List.of(bankkontoId)));
	}

	/** Ob das Konto einen Saldo hat; ohne fragt die erste Buchung nach dem Kontostand davor (BE-6). */
	public boolean vorhanden(UUID bankkontoId) {
		return repository.existsByBankkontoId(bankkontoId);
	}

	/** Der Kontostand vor der ersten Buchung (BE-6), am Ende von {@code datum}. */
	public void vorErsterBuchungEingeben(UUID bankkontoId, LocalDate datum, BigDecimal betrag) {
		repository.save(Saldo.eingegeben(bankkontoId, datum, betrag));
	}

	/** Nach dem Löschen der letzten Buchung eines Kontos ohne Auszug: Die nächste fragt neu (BE-6). */
	public void vorErsterBuchungEntfernen(UUID bankkontoId) {
		repository.findByBankkontoIdAndKontoauszugIdIsNull(bankkontoId).ifPresent(repository::delete);
	}

	/**
	 * Korrigiert den neuesten Saldo, wenn er eingegeben ist ({@link Salden#eingegebenerKontostand()}, KB-7).
	 *
	 * @throws IllegalStateException ohne eingegebenen Kontostand; das prüft der Aufrufer vorher
	 */
	public void eingegebenenKorrigieren(UUID bankkontoId, BigDecimal betrag) {
		Set<UUID> uebernommene = auszuege.uebernommene(List.of(bankkontoId)).stream()
				.map(UebernommenerAuszug::id)
				.collect(Collectors.toSet());
		Salden.neuester(Salden.gueltige(repository.findByBankkontoId(bankkontoId), uebernommene))
				.filter(Saldo::isEingegeben)
				.orElseThrow(() -> new IllegalStateException("Bank account %s has no entered balance."
						.formatted(bankkontoId)))
				.betragKorrigieren(betrag);
	}

	/**
	 * Speichert die Salden der übernommenen Auszüge: den Anfangssaldo am Tag vor dem Auszug, den Endsaldo an seinem
	 * letzten Tag. Ein eingegebener Saldo, den einer davon ersetzt (KS-12), bleibt gespeichert und zählt nur nicht
	 * mehr ({@link Salden}), damit er nach dem Löschen des Imports wieder gilt (ADR 0053).
	 */
	public void auszuegeUebernehmen(UUID bankkontoId, List<Auszugssalden> auszugssalden) {
		for (Auszugssalden auszug : auszugssalden) {
			if (auszug.anfangssaldo() != null) {
				repository.save(Saldo.ausAuszug(bankkontoId, auszug.kontoauszug(), Saldoart.ANFANGSSALDO,
						auszug.von().minusDays(1), auszug.anfangssaldo(), Saldoquelle.AUSZUG));
			}
			if (auszug.endsaldo() != null) {
				repository.save(Saldo.ausAuszug(bankkontoId, auszug.kontoauszug(), Saldoart.ENDSALDO, auszug.bis(),
						auszug.endsaldo(), auszug.endsaldoEingegeben() ? Saldoquelle.EINGABE : Saldoquelle.AUSZUG));
			}
		}
	}

	/**
	 * Beim Löschen eines Imports (IL-6, IL-7): die Salden seiner Auszüge, auch einen dort eingegebenen Endsaldo. Ein
	 * eingegebener Saldo, den sie ersetzt haben, zählt danach von selbst wieder.
	 */
	public void auszuegeEntfernen(UUID bankkontoId, Set<UUID> kontoauszugIds) {
		repository.findByBankkontoId(bankkontoId).stream()
				.filter(saldo -> saldo.getKontoauszugId() != null && kontoauszugIds.contains(saldo.getKontoauszugId()))
				.forEach(repository::delete);
	}

}
