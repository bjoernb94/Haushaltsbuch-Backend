package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Bankkonten des eigenen Haushalts ansehen, die der Nutzer sehen darf (Komponente {@code FINANZUEBERSICHT}, siehe
 * {@code SecurityConfig}). Ein privates Konto eines anderen Mitglieds gibt es für ihn nicht: 404 wie ein fremdes.
 * Anlegen, ändern und löschen: {@code bearbeitung.BankkontoController}.
 */
@RestController
@Tag(name = "Finanzen")
@RequestMapping("/api/finanzen/bankkonten")
class BankkontoAnsichtController {

	private final BankkontoAnsicht ansicht;

	BankkontoAnsichtController(BankkontoAnsicht ansicht) {
		this.ansicht = ansicht;
	}

	/**
	 * Nach Bank gruppiert, siehe {@code docs/api/finanzen.md}. 503, wenn Keycloak den Vornamen eines Inhabers nicht
	 * liefert.
	 */
	@GetMapping
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = KeycloakNichtErreichbarException.CODE)
	List<BankMitBankkontenAntwort> bankkontenAuflisten(@NutzerId UUID nutzerId) {
		return ansicht.jeBank(nutzerId);
	}

	/**
	 * Mit den Angaben für „Konto bearbeiten“. Unbekannte ID, Konto eines anderen Haushalts oder privates Konto eines
	 * anderen Mitglieds: 404. 503 wie beim Auflisten.
	 */
	@GetMapping("/{id}")
	@Fehlerantwort(status = HttpStatus.SERVICE_UNAVAILABLE, code = KeycloakNichtErreichbarException.CODE)
	BankkontoDetailsAntwort bankkontoAbrufen(@NutzerId UUID nutzerId, @PathVariable UUID id) {
		return ansicht.abrufen(id, nutzerId);
	}

}
