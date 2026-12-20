package de.bochmann.haushaltsbuch.nutzer.export;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Arbeitet die offenen Aufträge nacheinander ab (ADR 0041). Aufträge stehen in der Datenbank, nach einem Neustart geht
 * es also weiter. Scheitert ein Versuch, gleich warum, folgt der nächste nach einer Pause
 * ({@link Datenexport#PAUSEN}). Stürzt das Backend zwischen Versand und Vermerk ab, geht die Mail doppelt raus.
 */
@Component
class DatenexportJob {

	private static final Logger log = LoggerFactory.getLogger(DatenexportJob.class);

	private final DatenexportService datenexportService;

	private final DatenexportVersand versand;

	DatenexportJob(DatenexportService datenexportService, DatenexportVersand versand) {
		this.datenexportService = datenexportService;
		this.versand = versand;
	}

	@Scheduled(cron = "${haushaltsbuch.export.zeitplan}")
	void ausfuehren() {
		datenexportService.faellige().forEach(this::versuchen);
	}

	private void versuchen(UUID nutzerId) {
		if (!datenexportService.versuchBeginnen(nutzerId)) {
			return;
		}
		try {
			versand.verschicken(nutzerId);
			datenexportService.versandVermerken(nutzerId);
			log.info("Datenexport für Konto {} verschickt.", nutzerId);
		}
		catch (RuntimeException e) {
			log.warn("Datenexport für Konto {} gescheitert.", nutzerId, e);
			datenexportService.fehlversuchVermerken(nutzerId);
		}
	}

}
