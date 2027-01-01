package de.bochmann.haushaltsbuch.kategorien;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Der Kategorienkatalog des Haushalts; erreichbar mit Vertrags- oder Finanzübersicht ({@code GemeinsamerBereich}). */
@RestController
@Tag(name = "Kategorien")
@RequestMapping("/api/kategorien")
class KategorieController {

	private final Kategorien kategorien;

	KategorieController(Kategorien kategorien) {
		this.kategorien = kategorien;
	}

	/** Alle Kategorien, auch ausgeblendete, in der Reihenfolge des Katalogs. */
	@GetMapping
	List<KategorieAntwort> kategorienAbrufen() {
		return kategorien.alle();
	}

}
