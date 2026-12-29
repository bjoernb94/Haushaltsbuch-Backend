package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportDateiAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportUebernahmeAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportVorschauAntwort;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.UUID;

/**
 * Kontoauszüge zu einem Bankkonto hochladen, lesen lassen, die Vorschau entscheiden und übernehmen, einen
 * übernommenen Import wieder löschen (Komponente {@code FINANZUEBERSICHT}; Spec IM, LE, PR, IL).
 * Alles nur für Konten, die der Nutzer bearbeiten darf: Ein sichtbares Konto eines anderen Mitglieds ergibt 403
 * {@value NurFuerInhaberException#CODE}, ein Konto oder Import, den er nicht sieht, 404. Abrufen:
 * {@code ansicht.KontoimportAnsichtController}. Ablauf und Zustände:
 * {@code docs/api/finanzen.md}, Abschnitt „Kontoimport“.
 */
@RestController
@Tag(name = "Finanzen")
class KontoimportController {

	private final KontoimportService service;

	KontoimportController(KontoimportService service) {
		this.service = service;
	}

	@PostMapping("/api/finanzen/bankkonten/{bankkontoId}/importe")
	@ResponseStatus(HttpStatus.CREATED)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_OFFEN)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.BANK_NICHT_LESBAR)
	ResponseEntity<KontoimportAntwort> kontoimportAnlegen(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId) {
		KontoimportAntwort angelegt = service.anlegen(bankkontoId, nutzerId);
		return ResponseEntity.created(URI.create("/api/finanzen/importe/" + angelegt.id())).body(angelegt);
	}

	/**
	 * Verwirft einen offenen Import (LE-3) oder löscht einen übernommenen als Ganzes (IL-3). Ohne {@code version}:
	 * Verworfen wird auch, während der Job liest und den Import dabei ändert; gelöscht wird sofort (IL-3).
	 */
	@DeleteMapping("/api/finanzen/importe/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	void kontoimportVerwerfen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		service.verwerfen(id, nutzerId);
	}

	/** Eine Datei je Anfrage, im Teil {@code datei}; ohne {@code Location}, es gibt keinen Abruf einer Datei. */
	@PostMapping(path = "/api/finanzen/importe/{id}/dateien", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@Fehlerantwort(status = HttpStatus.BAD_REQUEST, code = KontoimportException.DATEI_LEER)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	@Fehlerantwort(status = HttpStatus.CONTENT_TOO_LARGE, code = Probleme.DATEI_ZU_GROSS)
	@Fehlerantwort(status = HttpStatus.CONTENT_TOO_LARGE, code = KontoimportException.IMPORT_ZU_GROSS)
	@Fehlerantwort(status = HttpStatus.CONTENT_TOO_LARGE, code = KontoimportException.DATEIEN_IM_HAUSHALT_ZU_GROSS)
	KontoimportDateiAntwort kontoimportDateiHochladen(@NutzerId UUID nutzerId, @PathVariable UUID id,
			@RequestPart("datei") MultipartFile datei) {
		return service.dateiHinzufuegen(id, datei.getOriginalFilename(), datei.getSize(), () -> inhalt(datei),
				nutzerId);
	}

	@DeleteMapping("/api/finanzen/importe/{id}/dateien/{dateiId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	void kontoimportDateiEntfernen(@NutzerId UUID nutzerId, @PathVariable UUID id, @PathVariable UUID dateiId) {
		service.dateiEntfernen(id, dateiId, nutzerId);
	}

	@PostMapping("/api/finanzen/importe/{id}/lesen")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_OHNE_DATEIEN)
	KontoimportAntwort kontoimportLesen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return service.lesen(id, nutzerId);
	}

	/** Ersetzt alle gespeicherten Eingaben der Vorschau und liefert die neu berechnete. */
	@PutMapping("/api/finanzen/importe/{id}/entscheidungen")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	KontoimportVorschauAntwort kontoimportEntscheidungenSpeichern(@NutzerId UUID nutzerId, @PathVariable UUID id,
			@Valid @RequestBody KontoimportEntscheidungen entscheidungen) {
		return service.entscheiden(id, entscheidungen, nutzerId);
	}

	/**
	 * Speichert die Buchungen (PR-7), mit den Entscheidungen wie beim Speichern; eine veraltete Vorschau ergibt 409
	 * {@value KontoimportException#VORSCHAU_VERALTET} (PR-12).
	 */
	@PostMapping("/api/finanzen/importe/{id}/uebernahme")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.IMPORT_NICHT_AENDERBAR)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.VORSCHAU_VERALTET)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = KontoimportException.KEINE_NEUEN_BUCHUNGEN)
	KontoimportUebernahmeAntwort kontoimportUebernehmen(@NutzerId UUID nutzerId, @PathVariable UUID id,
			@Valid @RequestBody KontoimportUebernahme uebernahme) {
		return service.uebernehmen(id, uebernahme, nutzerId);
	}

	@ExceptionHandler
	ProblemDetail nurFuerInhaber(NurFuerInhaberException e) {
		return Probleme.problem(HttpStatus.FORBIDDEN, NurFuerInhaberException.CODE, e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail kontoimport(KontoimportException e) {
		return Probleme.problem(e.getStatus(), e.getCode(), e.getMessage());
	}

	private static byte[] inhalt(MultipartFile datei) {
		try {
			return datei.getBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Uploaded file could not be read.", e);
		}
	}

}
