package de.bochmann.haushaltsbuch.finanzen.bankkonto.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonto;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.iban.Iban;
import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * Angaben des Formulars „Konto anlegen“. Bedeutung und Regeln der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Bankkonto anlegen“. Regeln über mehrere Felder prüft {@link Bankkontoregeln} am Bankkonto, Bank und IBAN gegen
 * Bankkatalog und Haushalt der {@link BankkontoService}. Inhaber und Sichtbarkeit nimmt die Anfrage noch nicht an
 * (#15), das Backend setzt sie.
 */
record BankkontoAnfrage(
		@Nullable String bankSchluessel,
		@Size(max = Bankkonto.BANK_NAME) @Nullable String bankName,
		@NotNull @Size(max = Bankkonto.NAME) String name,
		@NotNull Kontotyp kontotyp,
		@NotNull @ErlaubteWaehrung String waehrung,
		@NotNull @Iban String iban,
		@Zinssatz @Nullable String zinssatz) implements Bankkontoformular {
}
