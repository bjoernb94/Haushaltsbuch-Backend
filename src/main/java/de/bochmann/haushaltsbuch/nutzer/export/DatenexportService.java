package de.bochmann.haushaltsbuch.nutzer.export;

import de.bochmann.haushaltsbuch.nutzer.konto.NutzerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Die Aufträge für den Datenexport: anfordern und Stand lesen für den Controller, Versuche beginnen und ihr Ergebnis
 * vermerken für den {@link DatenexportJob}. Jede Änderung sperrt die Zeile. Ist der Nutzer inzwischen gelöscht, gibt es
 * auch den Auftrag nicht mehr; der Job vermerkt dann nichts.
 */
@Service
class DatenexportService {

	private final DatenexportRepository datenexportRepository;

	private final NutzerRepository nutzerRepository;

	private final Clock clock;

	DatenexportService(DatenexportRepository datenexportRepository, NutzerRepository nutzerRepository, Clock clock) {
		this.datenexportRepository = datenexportRepository;
		this.nutzerRepository = nutzerRepository;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	DatenexportAntwort stand(UUID nutzerId) {
		return datenexportRepository.findById(nutzerId).map(DatenexportAntwort::aus)
				.orElse(DatenexportAntwort.KEINER);
	}

	/** @throws ExportZuFruehException innerhalb der Sperre nach dem letzten Versand (429) */
	@Transactional
	DatenexportAntwort anfordern(UUID nutzerId) {
		// Den Nutzer sperren, weil es den Auftrag beim ersten Mal noch nicht gibt: Zwei gleichzeitige Anfragen
		// bekommen so dieselbe Antwort statt 409.
		nutzerRepository.findByIdGesperrt(nutzerId)
				.orElseThrow(() -> new IllegalStateException("Logged-in user " + nutzerId + " is not registered."));
		var jetzt = clock.instant();
		Datenexport export = datenexportRepository.findByIdGesperrt(nutzerId).orElse(null);
		if (export == null) {
			export = datenexportRepository.save(new Datenexport(nutzerId, jetzt));
		}
		else {
			export.anfordern(jetzt);
		}
		return DatenexportAntwort.aus(export);
	}

	@Transactional(readOnly = true)
	List<UUID> faellige() {
		return datenexportRepository.findFaellige(clock.instant());
	}

	/** @return ob der Versuch beginnen darf */
	@Transactional
	boolean versuchBeginnen(UUID nutzerId) {
		return datenexportRepository.findByIdGesperrt(nutzerId)
				.map(export -> export.versuchBeginnen(clock.instant()))
				.orElse(false);
	}

	@Transactional
	void versandVermerken(UUID nutzerId) {
		datenexportRepository.findByIdGesperrt(nutzerId)
				.ifPresent(export -> export.versandVermerken(clock.instant()));
	}

	@Transactional
	void fehlversuchVermerken(UUID nutzerId) {
		datenexportRepository.findByIdGesperrt(nutzerId)
				.ifPresent(export -> export.fehlversuchVermerken(clock.instant()));
	}

}
