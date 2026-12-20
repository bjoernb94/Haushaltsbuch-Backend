package de.bochmann.haushaltsbuch.nutzer.export;

import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Alle Daten des angemeldeten Nutzers als ZIP per Mail (#82, Art. 15 und 20 DSGVO). Hier nur der Auftrag und sein
 * Stand, verschickt wird im Hintergrund ({@link DatenexportJob}). Ohne Passwort, weil die Mail nur an die eigene
 * Adresse geht.
 */
@RestController
@Tag(name = "Nutzer")
@RequestMapping("/api/nutzer/ich/export")
class DatenexportController {

	private final DatenexportService datenexportService;

	DatenexportController(DatenexportService datenexportService) {
		this.datenexportService = datenexportService;
	}

	@GetMapping
	DatenexportAntwort meinDatenexport(@NutzerId UUID nutzerId) {
		return datenexportService.stand(nutzerId);
	}

	/**
	 * Ist schon ein Export offen, entsteht kein zweiter. Innerhalb der Sperre nach dem letzten Versand: 429
	 * {@value ExportZuFruehException#CODE}.
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Fehlerantwort(status = HttpStatus.TOO_MANY_REQUESTS, code = ExportZuFruehException.CODE)
	DatenexportAntwort meinenDatenexportAnfordern(@NutzerId UUID nutzerId) {
		return datenexportService.anfordern(nutzerId);
	}

	@ExceptionHandler
	ProblemDetail exportZuFrueh(ExportZuFruehException e) {
		return Probleme.problem(HttpStatus.TOO_MANY_REQUESTS, ExportZuFruehException.CODE, e.getMessage());
	}

}
