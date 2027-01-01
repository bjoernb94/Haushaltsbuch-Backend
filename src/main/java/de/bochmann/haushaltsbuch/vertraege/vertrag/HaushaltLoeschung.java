package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Löscht alle Vertragsdaten eines gelöschten Haushalts (#16): die Verträge mit ihren Kindtabellen. Den
 * Kategorienkatalog löscht das Modul {@code kategorien}. Synchron in der Transaktion des Löschens (ADR 0028), daher
 * {@code @EventListener} ohne eigene Transaktion: Scheitert das Löschen, wird auch der Haushalt nicht gelöscht.
 */
@Component
class HaushaltLoeschung {

	private final VertragRepository vertragRepository;

	HaushaltLoeschung(VertragRepository vertragRepository) {
		this.vertragRepository = vertragRepository;
	}

	@EventListener
	void haushaltGeloescht(HaushaltGeloescht ereignis) {
		vertragRepository.deleteAllByHaushalt(ereignis.haushaltId());
	}

}
