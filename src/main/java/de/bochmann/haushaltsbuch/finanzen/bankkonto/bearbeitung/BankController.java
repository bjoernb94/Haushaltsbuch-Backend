package de.bochmann.haushaltsbuch.finanzen.bankkonto.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bank.BankAntwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Auswahl der Bank beim Anlegen eines Bankkontos (Komponente {@code FINANZUEBERSICHT}). Liegt bei den Bankkonten,
 * weil die anderen Banken aus den sichtbaren Konten kommen.
 */
@RestController
@Tag(name = "Finanzen")
@RequestMapping("/api/finanzen/banken")
class BankController {

	private final BankkontoService service;

	BankController(BankkontoService service) {
		this.service = service;
	}

	/** Bekannte Banken, dann die anderen aus den sichtbaren Konten, siehe {@code docs/api/finanzen.md}. */
	@GetMapping
	List<BankAntwort> bankenAuflisten(@NutzerId UUID nutzerId) {
		return service.banken(nutzerId);
	}

}
