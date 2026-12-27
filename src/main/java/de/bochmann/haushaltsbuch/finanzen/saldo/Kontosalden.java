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
import java.util.Optional;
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
		Salden.neuester(repository.findByBankkontoId(bankkontoId))
				.filter(Saldo::isEingegeben)
				.orElseThrow(() -> new IllegalStateException("Bank account %s has no entered balance."
						.formatted(bankkontoId)))
				.betragKorrigieren(betrag);
	}

	/**
	 * Speichert die Salden der übernommenen Auszüge: den Anfangssaldo am Tag vor dem Auszug, den Endsaldo an seinem
	 * letzten Tag. Danach fällt jeder eingegebene Saldo weg, den ein Saldo aus einem Auszug am selben Tag oder später
	 * ersetzt (KS-12).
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
		ersetzteEingabenLoeschen(bankkontoId);
	}

	private void ersetzteEingabenLoeschen(UUID bankkontoId) {
		List<Saldo> alle = repository.findByBankkontoId(bankkontoId);
		Optional<LocalDate> letzterAusAuszug = alle.stream()
				.filter(saldo -> !saldo.isEingegeben())
				.map(Saldo::getDatum)
				.max(LocalDate::compareTo);
		letzterAusAuszug.ifPresent(letzter -> alle.stream()
				.filter(Saldo::isEingegeben)
				.filter(saldo -> !saldo.getDatum().isAfter(letzter))
				.forEach(repository::delete));
	}

}
