package de.bochmann.haushaltsbuch.nutzer.konto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Neue Sprache aus der Einstellungsseite „Sprache und Format“ und die {@code version} aus {@link ProfilAntwort}; Felder
 * siehe {@code docs/api.md}, Abschnitt „Profil“.
 */
record NutzerSpracheAenderung(
		@NotNull @ErlaubteSprache @Schema(implementation = Sprache.class) String sprache,
		@NotNull Long version) {

}
