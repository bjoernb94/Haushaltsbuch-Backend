package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.kategorien.KategorieErsetzt;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Stellt die Buchungen einer gelöschten Kategorie auf ihren Ersatz um (KT-9), in allen Konten des Haushalts, auch
 * solchen, die der Nutzer nicht sieht (HK-5); die Herkunft der Kategorie bleibt. Synchron in der Transaktion des
 * Löschens (ADR 0028), daher {@code @EventListener} ohne eigene Transaktion: Scheitert das Umstellen, bleibt auch die
 * Kategorie. Jede umgestellte Buchung bekommt eine neue {@code version}, damit ein offenes Formular die gelöschte
 * Kategorie nicht zurückschreibt; der Buchungsstand der Konten bleibt, eine offene Import-Vorschau gilt weiter.
 */
@Component
class BuchungKategorieErsetzung {

	private final BuchungRepository repository;

	BuchungKategorieErsetzung(BuchungRepository repository) {
		this.repository = repository;
	}

	@EventListener
	void kategorieErsetzt(KategorieErsetzt ereignis) {
		repository.findAllByKategorieId(ereignis.kategorieId())
				.forEach(buchung -> buchung.kategorieErsetzen(ereignis.ersatzId()));
	}

}
