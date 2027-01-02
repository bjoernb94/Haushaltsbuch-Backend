package de.bochmann.haushaltsbuch.finanzen.buchung.sammelzuordnung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Mehrere Buchungen eines Bankkontos gemeinsam zuordnen und das rückgängig machen (Komponente
 * {@code FINANZUEBERSICHT}, AN-16); Zugriff wie beim Ändern einer Buchung ({@code bearbeitung.BuchungController}).
 */
@RestController
@Tag(name = "Finanzen")
@RequestMapping("/api/finanzen/bankkonten/{bankkontoId}/buchungen/kategorien")
class SammelzuordnungController {

	private final SammelzuordnungService service;

	SammelzuordnungController(SammelzuordnungService service) {
		this.service = service;
	}

	@PutMapping
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	SammelzuordnungAntwort buchungenGemeinsamZuordnen(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId,
			@Valid @RequestBody SammelzuordnungAnfrage anfrage) {
		return service.zuordnen(bankkontoId, anfrage, nutzerId);
	}

	@PostMapping("/{zuordnungId}/zuruecknehmen")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	void gemeinsameZuordnungZuruecknehmen(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId,
			@PathVariable UUID zuordnungId) {
		service.zuruecknehmen(bankkontoId, zuordnungId, nutzerId);
	}

	@ExceptionHandler
	ProblemDetail nurFuerInhaber(NurFuerInhaberException e) {
		return Probleme.problem(HttpStatus.FORBIDDEN, NurFuerInhaberException.CODE, e.getMessage());
	}

}
