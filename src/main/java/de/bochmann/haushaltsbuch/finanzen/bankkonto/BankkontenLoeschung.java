package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Löscht alle Bankkonten eines gelöschten Haushalts, auch private aller Mitglieder. Synchron in der Transaktion des
 * Löschens (ADR 0028), daher {@code @EventListener} ohne eigene Transaktion: Scheitert das Löschen, wird auch der
 * Haushalt nicht gelöscht.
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

}
