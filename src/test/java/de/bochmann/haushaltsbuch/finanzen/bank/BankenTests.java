package de.bochmann.haushaltsbuch.finanzen.bank;

import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.kontoauszug.Bankkatalog;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class BankenTests {

	private static final Bank ING = new Bank("ING", "ING");

	private static final Bank DEUTSCHE_BANK = new Bank("DEUTSCHE_BANK", "Deutsche Bank");

	@Test
	void bekannteInDerReihenfolgeDesKatalogs() {
		assertThat(Banken.bekannte()).containsExactly(ING, DEUTSCHE_BANK, new Bank("FNZ", "FNZ Bank"));
	}

	@Test
	void bekannteMitSchluessel() {
		assertThat(Banken.mitSchluessel("DEUTSCHE_BANK")).contains(DEUTSCHE_BANK);
		assertThat(Banken.mitSchluessel("ing")).isEmpty();
		assertThat(Banken.mitSchluessel("SPARKASSE")).isEmpty();
	}

	@Test
	void bekannteMitNameOhneGrossUndKleinschreibung() {
		assertThat(Banken.mitName("ing")).contains(ING);
		assertThat(Banken.mitName("deutsche bank")).contains(DEUTSCHE_BANK);
		assertThat(Banken.mitName("deutsche_bank")).contains(DEUTSCHE_BANK);
		assertThat(Banken.mitName("Sparkasse")).isEmpty();
	}

	@Test
	void bankZurDeutschenIban() {
		assertThat(Banken.zurIban(Testibans.deutsch(Testibans.ING, 1234567890L))).contains(ING);
		assertThat(Banken.zurIban(Testibans.deutsch(Testibans.DEUTSCHE_BANK, 1234567L))).contains(DEUTSCHE_BANK);
		assertThat(Banken.zurIban(Testibans.deutsch(Testibans.COMMERZBANK, 532013000L))).isEmpty();
	}

	/** Für IBANs anderer Länder kennt der Katalog keine Bankleitzahlen, auch nicht für die ING in den Niederlanden. */
	@Test
	void keineBankZurAuslaendischenIban() {
		assertThat(Banken.zurIban("NL91ABNA0417164300")).isEmpty();
		assertThat(Banken.zurIban("NL20INGB0001234567")).isEmpty();
	}

	@Test
	void andereBankHatKeineLesbarenFormate() {
		assertThat(Banken.lesbareFormate(Bank.andere("Sparkasse"))).isEmpty();
	}

	/** Bisher liest die Bibliothek noch keine Bank; mit dem ersten Leser zeigt der Test, dass die Formate ankommen. */
	@Test
	void lesbareFormateWieImKatalog() {
		for (Bank bank : Banken.bekannte()) {
			var katalogbank = de.bochmann.haushaltsbuch.kontoauszug.Bank.valueOf(bank.schluessel());
			assertThat(Banken.lesbareFormate(bank)).map(Enum::name)
					.containsExactlyElementsOf(Bankkatalog.lesbareFormate(katalogbank).stream().map(Enum::name).toList());
		}
	}

	/** Ein neues Format der Bibliothek braucht auch hier eine Konstante, sonst scheiterte das Umwandeln. */
	@Test
	void jedesFormatDerBibliothekHatEineKonstante() {
		assertThat(Arrays.stream(Dateiformat.values()).map(Enum::name))
				.containsExactlyInAnyOrderElementsOf(Arrays.stream(
						de.bochmann.haushaltsbuch.kontoauszug.Dateiformat.values()).map(Enum::name).toList());
	}

}
