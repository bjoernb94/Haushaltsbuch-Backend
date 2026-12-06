package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import de.bochmann.haushaltsbuch.vertraege.kategorie.VertragKategorieService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Löscht alle Vertragsdaten eines gelöschten Haushalts (#16): erst die Verträge mit ihren Kindtabellen, dann die
 * eigenen Kategorien, auf die Verträge verweisen. Synchron in der Transaktion des Löschens (ADR 0028), daher
 * {@code @EventListener} ohne eigene Transaktion: Scheitert das Löschen, wird auch der Haushalt nicht gelöscht.
 */
@Component
class HaushaltLoeschung {

	private final VertragRepository vertragRepository;

	private final VertragKategorieService kategorieService;

	HaushaltLoeschung(VertragRepository vertragRepository, VertragKategorieService kategorieService) {
		this.vertragRepository = vertragRepository;
		this.kategorieService = kategorieService;
	}

	@EventListener
	void haushaltGeloescht(HaushaltGeloescht ereignis) {
		vertragRepository.deleteAllByHaushalt(ereignis.haushaltId());
		kategorieService.eigeneLoeschen(ereignis.haushaltId());
	}

}
