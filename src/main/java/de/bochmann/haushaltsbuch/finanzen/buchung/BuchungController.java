package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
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

import java.time.YearMonth;
import java.util.UUID;

/**
 * Buchungen eines Bankkontos, das der Nutzer sehen darf (Komponente {@code FINANZUEBERSICHT}). Ändern dürfen sie
 * Inhaber und bei gemeinsamen Konten alle (HR-1 bis HR-3), sonst 403 {@code NUR_FUER_INHABER}; ein Konto, das der
 * Nutzer nicht sieht, und eine Buchung eines anderen Kontos: 404. Lesen darf jeder, der das Konto sieht.
 */
@RestController
@Tag(name = "Finanzen")
@RequestMapping("/api/finanzen/bankkonten/{bankkontoId}/buchungen")
class BuchungController {

	private final BuchungService service;

	BuchungController(BuchungService service) {
		this.service = service;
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
		return service.auflisten(bankkontoId, monat, new Buchungssuche(suche, betrag, datum), nutzerId);
	}

	/**
	 * Ohne {@code Location}, weil es keinen Abruf einer einzelnen Buchung gibt; die Antwort enthält sie ganz.
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	BuchungAntwort buchungAnlegen(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId,
			@Valid @RequestBody BuchungAnfrage anfrage) {
		return service.anlegen(bankkontoId, anfrage, nutzerId);
	}

	@PutMapping("/{id}")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	BuchungAntwort buchungAendern(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId, @PathVariable UUID id,
			@Valid @RequestBody BuchungAenderung aenderung) {
		return service.aendern(bankkontoId, id, aenderung, nutzerId);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = AusKontoauszugException.CODE)
	void buchungLoeschen(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId, @PathVariable UUID id,
			@RequestParam long version) {
		service.loeschen(bankkontoId, id, version, nutzerId);
	}

	/** Kontostand vorher und nachher für die Rückfrage; ändert nichts. */
	@GetMapping("/{id}/loeschvorschau")
	@Fehlerantwort(status = HttpStatus.FORBIDDEN, code = NurFuerInhaberException.CODE)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = AusKontoauszugException.CODE)
	BuchungLoeschvorschauAntwort buchungLoeschvorschau(@NutzerId UUID nutzerId, @PathVariable UUID bankkontoId,
			@PathVariable UUID id) {
		return service.loeschvorschau(bankkontoId, id, nutzerId);
	}

	@ExceptionHandler
	ProblemDetail nurFuerInhaber(NurFuerInhaberException e) {
		return Probleme.problem(HttpStatus.FORBIDDEN, NurFuerInhaberException.CODE, e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail ausKontoauszug(AusKontoauszugException e) {
		return Probleme.problem(HttpStatus.CONFLICT, AusKontoauszugException.CODE, e.getMessage());
	}

}
