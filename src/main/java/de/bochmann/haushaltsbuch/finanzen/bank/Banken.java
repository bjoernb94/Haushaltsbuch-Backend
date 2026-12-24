package de.bochmann.haushaltsbuch.finanzen.bank;

import de.bochmann.haushaltsbuch.kontoauszug.Bankkatalog;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Der Bankkatalog der Bibliothek Kontoauszug-Import mit eigenen Typen (ADR 0044): welche Banken bekannt sind, welche
 * Bank zu einer deutschen IBAN gehört und welche Formate sich lesen lassen. Nur diese Klasse ruft den Katalog auf.
 * Spring-frei; der Katalog ändert sich nur mit einer neuen Version der Bibliothek.
 */
public final class Banken {

	private Banken() {
	}

	/** In der Reihenfolge des Katalogs, für die Auswahl beim Anlegen (KA-3). */
	public static List<Bank> bekannte() {
		return Bankkatalog.banken().stream().map(Banken::bank).toList();
	}

	/** Die bekannte Bank mit diesem Schlüssel, z.&nbsp;B. {@code ING}. */
	public static Optional<Bank> mitSchluessel(String schluessel) {
		return Bankkatalog.banken().stream()
				.filter(bank -> bank.name().equals(schluessel))
				.findFirst()
				.map(Banken::bank);
	}

	/**
	 * Die bekannte Bank, deren Anzeigename oder Schlüssel dieser Name ist, ohne Groß- und Kleinschreibung. Wer „ing“
	 * als andere Bank eingibt, meint die ING aus der Auswahl.
	 */
	public static Optional<Bank> mitName(String name) {
		String gesucht = name.toLowerCase(Locale.ROOT);
		return Bankkatalog.banken().stream()
				.filter(bank -> bank.getAnzeigename().toLowerCase(Locale.ROOT).equals(gesucht)
						|| bank.name().toLowerCase(Locale.ROOT).equals(gesucht))
				.findFirst()
				.map(Banken::bank);
	}

	/**
	 * Die bekannte Bank, zu der die Bankleitzahl einer deutschen IBAN gehört. Leer bei einer Bank, die nicht im Katalog
	 * steht, und bei jeder IBAN, die nicht mit {@code DE} beginnt: Für die kennt der Katalog keine Bankleitzahlen.
	 *
	 * @param iban bereinigt, mit gültiger Prüfsumme
	 */
	public static Optional<Bank> zurIban(String iban) {
		return Optional.ofNullable(Bankkatalog.bankZurIban(iban)).map(Banken::bank);
	}

	/** Leer bei einer anderen Bank und bei einer bekannten, deren Auszüge sich noch nicht lesen lassen. */
	public static List<Dateiformat> lesbareFormate(Bank bank) {
		if (!bank.bekannt()) {
			return List.of();
		}
		var katalogbank = de.bochmann.haushaltsbuch.kontoauszug.Bank.valueOf(bank.schluessel());
		return Bankkatalog.lesbareFormate(katalogbank).stream()
				.map(format -> Dateiformat.valueOf(format.name()))
				.toList();
	}

	private static Bank bank(de.bochmann.haushaltsbuch.kontoauszug.Bank bank) {
		return new Bank(bank.name(), bank.getAnzeigename());
	}

}
