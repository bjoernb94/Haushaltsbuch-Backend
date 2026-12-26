package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungssuche;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.UUID;

/**
 * Buchungen eines Bankkontos auflisten, das der Nutzer sehen darf (Komponente {@code FINANZUEBERSICHT}); ein Konto, das
 * er nicht sieht: 404. Erfassen, ändern und löschen: {@code bearbeitung.BuchungController}.
 */
@RestController
@Tag(name = "Finanzen")
@RequestMapping("/api/finanzen/bankkonten/{bankkontoId}/buchungen")
class BuchungAnsichtController {

	private final BuchungAnsicht ansicht;

	BuchungAnsichtController(BuchungAnsicht ansicht) {
		this.ansicht = ansicht;
	}

	/**
	 * Ungültige Suchangaben sind 400 {@code ANFRAGE_UNGUELTIG}: Die SPA übersetzt die Eingabe vorher
	 * ({@link Buchungssuche}).
	 */
	@GetMapping
	BuchungslisteAntwort buchungenAuflisten(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId,
			@RequestParam(required = false) @Nullable YearMonth monat,
			@RequestParam(required = false) @Nullable String suche,
			@RequestParam(required = false) @Pattern(regexp = Buchungssuche.BETRAG) @Nullable String betrag,
			@RequestParam(required = false) @Pattern(regexp = Buchungssuche.DATUM) @Nullable String datum) {
		return ansicht.auflisten(bankkontoId, monat, new Buchungssuche(suche, betrag, datum), nutzerId);
	}

}
