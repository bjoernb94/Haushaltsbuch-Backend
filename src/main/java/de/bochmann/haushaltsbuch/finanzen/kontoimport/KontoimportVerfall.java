package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * Löscht offene Importe, die {@link Kontoimport#FRIST} lang niemand geändert hat, mit Dateien und Auszügen: Sie
 * enthalten Kontodaten (Spec „Daten und Backend“, Zwischenspeicher). Über alle Haushalte in einer Anweisung, ohne
 * Haushalt; Abfragen des Fortschritts verlängern die Frist nicht.
 */
@Component
class KontoimportVerfall {

	private static final Logger log = LoggerFactory.getLogger(KontoimportVerfall.class);

	private final KontoimportRepository repository;

	private final Clock clock;

	KontoimportVerfall(KontoimportRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	@Scheduled(cron = "${haushaltsbuch.kontoimport.verfall-zeitplan}")
	@Transactional
	void ausfuehren() {
		int geloescht = repository.deleteVerfallene(clock.instant().minus(Kontoimport.FRIST));
		if (geloescht > 0) {
			log.info("{} unbestätigte Kontoimporte nach {} Tagen gelöscht.", geloescht, Kontoimport.FRIST.toDays());
		}
	}

}
