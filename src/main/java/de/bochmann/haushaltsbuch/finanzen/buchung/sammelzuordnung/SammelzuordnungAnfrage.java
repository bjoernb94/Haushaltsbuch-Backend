package de.bochmann.haushaltsbuch.finanzen.buchung.sammelzuordnung;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Mehrere Buchungen eines Kontos gemeinsam zuordnen (AN-16). Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Buchungen gemeinsam zuordnen“.
 */
record SammelzuordnungAnfrage(
		@NotNull @Size(min = 1, max = SammelzuordnungService.HOECHSTENS_BUCHUNGEN) List<@NotNull UUID> buchungIds,
		@Nullable UUID kategorieId) {
}
