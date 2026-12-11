package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.openapi.Fehlerantwort;
import de.bochmann.haushaltsbuch.shared.security.AngemeldeterNutzer;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

/**
 * Der Haushalt des angemeldeten Nutzers. Nach der Registrierung (Schritt 1, nur das Konto) richtet der Nutzer hier
 * seinen Haushalt ein (Schritt 2); bis dahin liefert {@code GET /api/nutzer/ich/komponenten} 404
 * {@value Probleme#KEIN_HAUSHALT}.
 */
@RestController
@Tag(name = "Haushalt")
@RequestMapping("/api/haushalt")
class HaushaltController {

	private final HaushaltService haushaltService;

	HaushaltController(HaushaltService haushaltService) {
		this.haushaltService = haushaltService;
	}

	/** Gehört der Nutzer schon einem Haushalt an: 409. */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED) // für die OpenAPI-Beschreibung; den Status setzt ResponseEntity
	@Fehlerantwort(status = HttpStatus.CONFLICT, code = Probleme.KONFLIKT)
	ResponseEntity<HaushaltAntwort> haushaltEinrichten(Authentication authentication,
			@Valid @RequestBody HaushaltAnfrage anfrage) {
		HaushaltAntwort haushalt = haushaltService.einrichten(nutzerId(authentication),
				Waehrung.aus(anfrage.waehrung()), anfrage.komponenten());
		// Der Haushalt hat keine ID im Pfad: Jeder Nutzer hat höchstens einen.
		var location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
		return ResponseEntity.created(location).body(haushalt);
	}

	private static UUID nutzerId(Authentication authentication) {
		// Kann nicht anonym erreicht werden (SecurityConfig), nur ein Token ohne gültiges sub.
		return AngemeldeterNutzer.id(authentication)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
	}

}
