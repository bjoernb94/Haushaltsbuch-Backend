package de.bochmann.haushaltsbuch.nutzer.konto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Neues Format aus der Einstellungsseite „Sprache und Format“ und die {@code version} aus {@link ProfilAntwort}; Felder
 * siehe {@code docs/api.md}, Abschnitt „Profil“.
 */
record NutzerFormatAenderung(
		@NotNull @ErlaubtesFormat @Schema(implementation = Format.class) String format,
		@NotNull Long version) {

}
