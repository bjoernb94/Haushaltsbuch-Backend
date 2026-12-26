package de.bochmann.haushaltsbuch.finanzen.bankkonto.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonto;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontostandbetrag;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.iban.Iban;
import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * Angaben des Formulars „Konto bearbeiten“ (KB-1): alle Felder wie in {@link BankkontoAnfrage} plus die
 * {@code version} aus der Antwort, gegen die der Service prüft, ob inzwischen jemand anderes geändert hat. Ein eigenes
 * Schema, damit {@code version} in der OpenAPI Pflicht ist und beim Anlegen nicht auftaucht; die Feldliste muss mit
 * {@link BankkontoAnfrage} übereinstimmen. Dazu kommt {@code kontostand} (KB-7), den es beim Anlegen noch nicht gibt;
 * ob er Pflicht ist, hängt an den Buchungen und prüft der {@link BankkontoService}. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Bankkonto ändern“.
 */
record BankkontoAenderung(
		@NotNull Long version,
		@Nullable String bankSchluessel,
		@Size(max = Bankkonto.BANK_NAME) @Nullable String bankName,
		@NotNull @Size(max = Bankkonto.NAME) String name,
		@NotNull Kontotyp kontotyp,
		@NotNull @ErlaubteWaehrung String waehrung,
		@NotNull @Iban String iban,
		@Zinssatz @Nullable String zinssatz,
		@Kontostandbetrag @Nullable String kontostand) implements Bankkontoformular {
}
