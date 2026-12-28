package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Kennzahlen über die Bankkonten, die der Nutzer sehen darf, für den Kopf der Finanzübersicht und die Kachel der
 * Startseite (Komponente {@code FINANZUEBERSICHT}, siehe {@code SecurityConfig}).
 */
@RestController
@Tag(name = "Finanzen")
class FinanzuebersichtController {

	private final BankkontoAnsicht ansicht;

	FinanzuebersichtController(BankkontoAnsicht ansicht) {
		this.ansicht = ansicht;
	}

	/** Zum heutigen Tag berechnet, siehe {@code docs/api/finanzen.md}, Abschnitt „Kennzahlen“. */
	@GetMapping("/api/finanzen/uebersicht")
	FinanzuebersichtAntwort finanzuebersichtAbrufen(@NutzerId UUID nutzerId) {
		return ansicht.uebersicht(nutzerId);
	}

}
