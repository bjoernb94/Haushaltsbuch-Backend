package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.security.NutzerId;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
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
 * Der Kategorienkatalog des Haushalts: abrufen, anlegen, ändern und löschen; erreichbar mit Vertrags- oder Finanzübersicht
 * ({@code GemeinsamerBereich}), für alle Mitglieder (HK-1).
 */
@RestController
@Tag(name = "Kategorien")
@RequestMapping("/api/kategorien")
class KategorieController {

	static final String ZU_VIELE_KATEGORIEN = "ZU_VIELE_KATEGORIEN";

	private final Kategorien kategorien;

	private final KategorieService service;

	KategorieController(Kategorien kategorien, KategorieService service) {
		this.kategorien = kategorien;
		this.service = service;
	}

	/** Alle Kategorien, auch ausgeblendete, in der Reihenfolge des Katalogs, mit ihrer Nutzung. */
	@GetMapping
	List<KategorieAntwort> kategorienAbrufen(@NutzerId UUID nutzerId) {
		return kategorien.alle(nutzerId);
	}

	/** Eine eigene Kategorie; hat der Haushalt schon zu viele: 409 {@code ZU_VIELE_KATEGORIEN}. */
	@PostMapping
	// für die OpenAPI-Beschreibung; den Status setzt ResponseEntity
	@ResponseStatus(HttpStatus.CREATED)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = ZU_VIELE_KATEGORIEN)
	ResponseEntity<KategorieAntwort> kategorieAnlegen(@Valid @RequestBody KategorieAnfrage anfrage) {
		KategorieAntwort kategorie = service.anlegen(anfrage);
		var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(kategorie.id())
				.toUri();
		return ResponseEntity.created(location).body(kategorie);
	}

	/** Ersetzt alle Angaben, auch {@code ausgeblendet}; veraltete {@code version}: 409. */
	@PutMapping("/{id}")
	KategorieAntwort kategorieAendern(@NutzerId UUID nutzerId, @PathVariable UUID id,
			@Valid @RequestBody KategorieAenderung aenderung) {
		return service.aendern(id, aenderung, nutzerId);
	}

	/**
	 * Löscht endgültig; eine benutzte Kategorie nur mit {@code ersatzId}, sonst 409 {@code WIRD_VERWENDET}. Ein
	 * unpassender Ersatz ist ein Feldfehler an {@code ersatzId}; veraltete {@code version}: 409.
	 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Fehlerantwort(status = HttpStatus.BAD_REQUEST, code = Probleme.VALIDIERUNG)
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = Probleme.WIRD_VERWENDET)
	void kategorieLoeschen(@NutzerId UUID nutzerId, @PathVariable UUID id, @RequestParam long version,
			@RequestParam(required = false) @Nullable UUID ersatzId) {
		service.loeschen(id, version, ersatzId, nutzerId);
	}

	@ExceptionHandler
	ProblemDetail zuVieleKategorien(ZuVieleKategorienException e) {
		return Probleme.problem(HttpStatus.CONFLICT, ZU_VIELE_KATEGORIEN, e.getMessage());
	}

}
