package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.UUID;

/**
 * Bankkonten des eigenen Haushalts, die der Nutzer sehen darf (Komponente {@code FINANZUEBERSICHT}, siehe
 * {@code SecurityConfig}). Ein privates Konto eines anderen Mitglieds gibt es für ihn nicht: 404 wie ein fremdes.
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

	/**
	 * Nach Bank gruppiert, siehe {@code docs/api/finanzen.md}. 503, wenn Keycloak den Vornamen eines Inhabers nicht
	 * liefert.
	 */
	@GetMapping
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = KeycloakNichtErreichbarException.CODE)
	List<BankMitBankkontenAntwort> bankkontenAuflisten(@NutzerId UUID nutzerId) {
		return service.jeBank(nutzerId);
	}

	@PostMapping
	// für die OpenAPI-Beschreibung; den Status setzt ResponseEntity
	@ResponseStatus(HttpStatus.CREATED)
	ResponseEntity<BankkontoAntwort> bankkontoAnlegen(@NutzerId UUID nutzerId,
			@Valid @RequestBody BankkontoAnfrage anfrage) {
		BankkontoAntwort bankkonto = service.anlegen(anfrage, nutzerId);
		var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(bankkonto.id())
				.toUri();
		return ResponseEntity.created(location).body(bankkonto);
	}

	/**
	 * Mit den Angaben für „Konto bearbeiten“. Unbekannte ID, Konto eines anderen Haushalts oder privates Konto eines
	 * anderen Mitglieds: 404. 503 wie beim Auflisten.
	 */
	@GetMapping("/{id}")
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = KeycloakNichtErreichbarException.CODE)
	BankkontoDetailsAntwort bankkontoAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return service.abrufen(id, nutzerId);
	}

	/**
	 * Ersetzt alle Angaben; veraltete {@code version}: 409, sichtbares eigenes Konto eines anderen Mitglieds: 403
	 * {@code NUR_FUER_INHABER}, sonst nicht sichtbar: 404.
	 */
	@PutMapping("/{id}")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NUR_FUER_INHABER)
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
