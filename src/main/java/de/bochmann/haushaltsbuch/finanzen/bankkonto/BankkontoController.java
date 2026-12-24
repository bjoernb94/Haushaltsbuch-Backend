package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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

	private final BankkontoService service;

	BankkontoController(BankkontoService service) {
		this.service = service;
	}

	/** Nach Bank gruppiert, siehe {@code docs/api/finanzen.md}. */
	@GetMapping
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

	/** Unbekannte ID, Konto eines anderen Haushalts oder privates Konto eines anderen Mitglieds: 404. */
	@GetMapping("/{id}")
	BankkontoAntwort bankkontoAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return service.abrufen(id, nutzerId);
	}

}
