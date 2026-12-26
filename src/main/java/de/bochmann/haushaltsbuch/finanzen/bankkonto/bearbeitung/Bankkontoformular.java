package de.bochmann.haushaltsbuch.finanzen.bankkonto.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import org.jspecify.annotations.Nullable;

/**
 * Die Felder der Formulare „Konto anlegen“ ({@link BankkontoAnfrage}) und „Konto bearbeiten“
 * ({@link BankkontoAenderung}), damit der {@link BankkontoService} beide gleich bereinigt und prüft.
 */
sealed interface Bankkontoformular permits BankkontoAnfrage, BankkontoAenderung {

	@Nullable String bankSchluessel();

	@Nullable String bankName();

	String name();

	Kontotyp kontotyp();

	String waehrung();

	String iban();

	@Nullable String zinssatz();

}
