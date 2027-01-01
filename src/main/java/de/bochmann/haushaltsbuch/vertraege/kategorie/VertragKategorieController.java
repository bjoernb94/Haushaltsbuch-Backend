package de.bochmann.haushaltsbuch.vertraege.kategorie;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Auswahlliste „Kategorie“ im Vertragsformular der heutigen SPA. Entfällt, sobald die SPA den Katalog
 * ({@code GET /api/kategorien}) nutzt (#416).
 */
@RestController
@Tag(name = "Verträge")
@RequestMapping("/api/vertraege/kategorien")
class VertragKategorieController {

	private final VertragKategorieService service;

	VertragKategorieController(VertragKategorieService service) {
		this.service = service;
	}

	/** In der Reihenfolge des Katalogs, siehe {@link VertragKategorieService#auswahl()}. */
	@GetMapping
	List<VertragKategorieAntwort> vertragskategorienAbrufen() {
		return service.auswahl();
	}

}
