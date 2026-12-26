package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Die Angaben, die {@link Bankkonto#setzen} übernimmt, schon bereinigt: IBAN ohne Leerzeichen in Großbuchstaben, der
 * Name einer anderen Bank in der Schreibweise, die der Haushalt schon verwendet.
 */
public record Bankkontoangaben(
		@Nullable String bankSchluessel,
		@Nullable String bankName,
		String name,
		Kontotyp kontotyp,
		Waehrung waehrung,
		String iban,
		@Nullable BigDecimal zinssatz) {
}
