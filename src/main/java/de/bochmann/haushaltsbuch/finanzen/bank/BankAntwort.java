package de.bochmann.haushaltsbuch.finanzen.bank;

import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.finanzen.bank.Banken;
import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Eine Bank für Auswahl und Gruppen. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Banken“. */
public record BankAntwort(@Nullable String schluessel, String name, List<Dateiformat> lesbareFormate) {

	public static BankAntwort aus(Bank bank) {
		return new BankAntwort(bank.schluessel(), bank.name(), Banken.lesbareFormate(bank));
	}

}
