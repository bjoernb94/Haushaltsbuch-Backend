package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import de.bochmann.haushaltsbuch.haushalt.MitgliedEntfernt;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Löscht Bankkonten mit Buchungen, Salden und Importen (Kaskade in der Datenbank): alle eines gelöschten Haushalts,
 * auch private aller Mitglieder, und die eines entfernten Mitglieds, private und sichtbare (#368). Synchron in der
 * Transaktion des Auslösers (ADR 0028), daher {@code @EventListener} ohne eigene Transaktion: Scheitert das Löschen,
 * wird auch der Haushalt oder das Mitglied nicht entfernt.
 */
@Component
class BankkontenLoeschung {

	private final BankkontoRepository repository;

	BankkontenLoeschung(BankkontoRepository repository) {
		this.repository = repository;
	}

	@EventListener
	void haushaltGeloescht(HaushaltGeloescht ereignis) {
		repository.deleteAllByHaushalt(ereignis.haushaltId());
	}

	@EventListener
	void mitgliedEntfernt(MitgliedEntfernt ereignis) {
		repository.deleteAllByHaushaltUndInhaber(ereignis.haushaltId(), ereignis.nutzerId());
	}

}
