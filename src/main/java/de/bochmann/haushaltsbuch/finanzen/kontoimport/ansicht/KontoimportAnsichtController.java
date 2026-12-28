package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Einen Kontoimport und seine Vorschau abrufen, die übernommenen Importe eines Kontos auflisten und die Rückfrage vor
 * dem Löschen berechnen (Komponente {@code FINANZUEBERSICHT}); nur für Konten, die der Nutzer bearbeiten darf, sonst
 * 403 {@value NurFuerInhaberException#CODE} oder 404. Anlegen, Dateien, Lesen, Entscheidungen, Verwerfen und Löschen:
 * {@code bearbeitung.KontoimportController}.
 */
@RestController
@Tag(name = "Finanzen")
class KontoimportAnsichtController {

	private final KontoimportAnsicht ansicht;

	private final KontoimportVorschau vorschau;

	KontoimportAnsichtController(KontoimportAnsicht ansicht, KontoimportVorschau vorschau) {
		this.ansicht = ansicht;
		this.vorschau = vorschau;
	}

	/** Die SPA fragt hier den Fortschritt ab, solange gelesen wird (ADR 0048). */
	@GetMapping("/api/finanzen/importe/{id}")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	KontoimportAntwort kontoimportAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return ansicht.abrufen(id, nutzerId);
	}

	/**
	 * Erst wenn alle Dateien gelesen sind ({@code PRUEFEN}); rechnet bei jedem Abruf neu, mit dem Konto, wie es jetzt
	 * ist.
	 */
	@GetMapping("/api/finanzen/importe/{id}/vorschau")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	KontoimportVorschauAntwort kontoimportVorschauAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return vorschau.abrufen(id, nutzerId);
	}

	/** Die übernommenen Importe, der neueste zuerst und vollständig (IL-1, IL-2). */
	@GetMapping("/api/finanzen/bankkonten/{bankkontoId}/importe")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	List<UebernommenerImportAntwort> kontoimporteAuflisten(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId) {
		return ansicht.auflisten(bankkontoId, nutzerId);
	}

	/** Für die Rückfrage vor dem Löschen eines übernommenen Imports (IL-3); ändert nichts. */
	@GetMapping("/api/finanzen/importe/{id}/loeschvorschau")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	KontoimportLoeschvorschauAntwort kontoimportLoeschvorschauAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return ansicht.loeschvorschau(id, nutzerId);
	}

	/** Die einzelnen Dubletten einer Datei; die SPA lädt sie erst beim Aufklappen. */
	@GetMapping("/api/finanzen/importe/{id}/vorschau/dateien/{dateiId}/dubletten")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	KontoimportDublettenAntwort kontoimportDublettenAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id,
			@PathVariable UUID dateiId) {
		return vorschau.dublettenAbrufen(id, dateiId, nutzerId);
	}

	@ExceptionHandler
	ProblemDetail kontoimport(KontoimportException e) {
		return Probleme.problem(e.getStatus(), e.getCode(), e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail nurFuerInhaber(NurFuerInhaberException e) {
		return Probleme.problem(HttpStatus.FORBIDDEN, NurFuerInhaberException.CODE, e.getMessage());
	}

}
