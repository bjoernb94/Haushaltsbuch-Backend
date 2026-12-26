package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Verträge des eigenen Haushalts ansehen (Komponente {@code VERTRAGSUEBERSICHT}, siehe {@code SecurityConfig}).
 * Anlegen, ändern, wiederaufnehmen und löschen: {@code bearbeitung.VertragController}.
 */
@RestController
@Tag(name = "Verträge")
@RequestMapping("/api/vertraege")
class VertragAnsichtController {

	private final VertragAnsicht ansicht;

	VertragAnsichtController(VertragAnsicht ansicht) {
		this.ansicht = ansicht;
	}

	/** Sortiert nach Dringlichkeit der Kündigung, siehe {@code docs/api/vertraege.md}. */
	@GetMapping
	List<VertragAntwort> vertraegeAuflisten() {
		return ansicht.auflisten();
	}

	/** Laufende Verträge, Kosten je Währung und die nächsten Kündigungsfristen, siehe {@code docs/api/vertraege.md}. */
	@GetMapping("/uebersicht")
	VertragsuebersichtAntwort vertragsuebersichtAbrufen() {
		return ansicht.uebersicht();
	}

	/** Unbekannte ID oder Vertrag eines anderen Haushalts: 404. */
	@GetMapping("/{id}")
	VertragAntwort vertragAbrufen(@PathVariable UUID id) {
		return ansicht.abrufen(id);
	}

}
