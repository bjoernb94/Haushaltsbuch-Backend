package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.kategorien.KategorieErsetzt;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Stellt die Verträge einer gelöschten Kategorie auf ihren Ersatz um (KT-9). Verträge sieht jedes Mitglied, es sind
 * also alle des Haushalts. Synchron in der Transaktion des Löschens (ADR 0028), daher {@code @EventListener} ohne
 * eigene Transaktion: Scheitert das Umstellen, bleibt auch die Kategorie. Jeder umgestellte Vertrag bekommt eine neue
 * {@code version}, damit ein offenes Formular die gelöschte Kategorie nicht zurückschreibt.
 */
@Component
class VertragKategorieErsetzung {

	private final VertragRepository repository;

	VertragKategorieErsetzung(VertragRepository repository) {
		this.repository = repository;
	}

	@EventListener
	void kategorieErsetzt(KategorieErsetzt ereignis) {
		repository.findAllByKategorieId(ereignis.kategorieId())
				.forEach(vertrag -> vertrag.kategorieErsetzen(ereignis.ersatzId()));
	}

}
