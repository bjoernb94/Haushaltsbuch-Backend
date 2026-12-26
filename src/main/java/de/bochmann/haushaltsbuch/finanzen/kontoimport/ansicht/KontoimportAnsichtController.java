package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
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

import java.util.UUID;

/**
 * Einen Kontoimport abrufen (Komponente {@code FINANZUEBERSICHT}); nur für Konten, die der Nutzer bearbeiten darf,
 * sonst 403 {@value NurFuerInhaberException#CODE} oder 404. Anlegen, Dateien, Lesen und Verwerfen:
 * {@code bearbeitung.KontoimportController}.
 */
@RestController
@Tag(name = "Finanzen")
class KontoimportAnsichtController {

	private final KontoimportAnsicht ansicht;

	KontoimportAnsichtController(KontoimportAnsicht ansicht) {
		this.ansicht = ansicht;
	}

	/** Die SPA fragt hier den Fortschritt ab, solange gelesen wird (ADR 0048). */
	@GetMapping("/api/finanzen/importe/{id}")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	KontoimportAntwort kontoimportAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return ansicht.abrufen(id, nutzerId);
	}

	@ExceptionHandler
	ProblemDetail nurFuerInhaber(NurFuerInhaberException e) {
		return Probleme.problem(HttpStatus.FORBIDDEN, NurFuerInhaberException.CODE, e.getMessage());
	}

}
