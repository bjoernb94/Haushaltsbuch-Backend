package de.bochmann.haushaltsbuch.finanzen.bankkonto.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht.BankkontoAntwort;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht.BankkontoDetailsAntwort;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

/**
 * Bankkonten des eigenen Haushalts anlegen, ändern und löschen (Komponente {@code FINANZUEBERSICHT}, siehe
 * {@code SecurityConfig}). Ein privates Konto eines anderen Mitglieds gibt es für den Nutzer nicht: 404 wie ein
 * fremdes. Ansehen: {@code ansicht.BankkontoAnsichtController}.
 */
@RestController
@Tag(name = "Finanzen")
@RequestMapping("/api/finanzen/bankkonten")
class BankkontoController {

	static final String NUR_FUER_INHABER = NurFuerInhaberException.CODE;

	private final BankkontoService service;

	BankkontoController(BankkontoService service) {
		this.service = service;
	}

	/** Legen zwei gleichzeitig dieselbe IBAN an, verletzt der zweite {@code bankkonto_iban_eindeutig}: 409. */
	@PostMapping
	// für die OpenAPI-Beschreibung; den Status setzt ResponseEntity
	@ResponseStatus(HttpStatus.CREATED)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = Probleme.KONFLIKT)
	ResponseEntity<BankkontoAntwort> bankkontoAnlegen(@NutzerId UUID nutzerId,
			@Valid @RequestBody BankkontoAnfrage anfrage) {
		BankkontoAntwort bankkonto = service.anlegen(anfrage, nutzerId);
		var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(bankkonto.id())
				.toUri();
		return ResponseEntity.created(location).body(bankkonto);
	}

	/**
	 * Ersetzt alle Angaben; veraltete {@code version} oder gleichzeitig vergebene IBAN wie beim Anlegen: 409,
	 * sichtbares eigenes Konto eines anderen Mitglieds: 403 {@code NUR_FUER_INHABER}, sonst nicht sichtbar: 404.
	 */
	@PutMapping("/{id}")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NUR_FUER_INHABER)
	// auch ohne Versionsprüfung möglich: gleichzeitig vergebene IBAN
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = Probleme.KONFLIKT)
	BankkontoDetailsAntwort bankkontoAendern(@NutzerId UUID nutzerId, @PathVariable UUID id,
			@Valid @RequestBody BankkontoAenderung aenderung) {
		return service.aendern(id, aenderung, nutzerId);
	}

	/**
	 * Löscht endgültig, mit Buchungen und Importen; {@code version} wie beim Ändern (veraltet: 409). 403 und 404 wie
	 * beim Ändern.
	 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NUR_FUER_INHABER)
	void bankkontoLoeschen(@NutzerId UUID nutzerId, @PathVariable UUID id, @RequestParam long version) {
		service.loeschen(id, version, nutzerId);
	}

	@ExceptionHandler
	ProblemDetail nurFuerInhaber(NurFuerInhaberException e) {
		return Probleme.problem(HttpStatus.FORBIDDEN, NUR_FUER_INHABER, e.getMessage());
	}

}
