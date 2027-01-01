package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Löscht den Katalog eines gelöschten Haushalts. Synchron in der Transaktion des Löschens (ADR 0028), daher
 * {@code @EventListener} ohne eigene Transaktion. Verträge verweisen ohne Fremdschlüssel auf Kategorien (ADR 0005);
 * die Reihenfolge der Listener ist deshalb egal.
 */
@Component
class KatalogLoeschung {

	private final KategorieRepository repository;

	KatalogLoeschung(KategorieRepository repository) {
		this.repository = repository;
	}

	@EventListener
	void haushaltGeloescht(HaushaltGeloescht ereignis) {
		repository.deleteAllByHaushalt(ereignis.haushaltId());
	}

}
