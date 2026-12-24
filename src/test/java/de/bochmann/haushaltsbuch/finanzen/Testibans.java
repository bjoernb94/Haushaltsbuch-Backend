package de.bochmann.haushaltsbuch.finanzen;

import java.math.BigInteger;

/** Gültige IBANs für Tests, mit berechneten Prüfziffern. Die Kontonummern sind ausgedacht. */
public final class Testibans {

	/** Bankleitzahl der ING im Bankkatalog. */
	public static final String ING = "50010517";

	/** Bankleitzahl der Deutschen Bank (Berlin) im Bankkatalog. */
	public static final String DEUTSCHE_BANK = "10070000";

	/** Bankleitzahl der Commerzbank (Köln), nicht im Bankkatalog. */
	public static final String COMMERZBANK = "37040044";

	private Testibans() {
	}

	/** Deutsche IBAN aus Bankleitzahl und Kontonummer (bis zu zehn Stellen), bereinigt. */
	public static String deutsch(String bankleitzahl, long kontonummer) {
		String bban = bankleitzahl + "%010d".formatted(kontonummer);
		// Prüfziffern nach ISO 13616: BBAN + "DE00" als Zahl (D = 13, E = 14), 98 minus Rest modulo 97.
		int rest = new BigInteger(bban + "131400").mod(BigInteger.valueOf(97)).intValue();
		return "DE%02d%s".formatted(98 - rest, bban);
	}

	/** In Vierergruppen und klein, wie ein Nutzer sie eintippen darf. */
	public static String eingetippt(String iban) {
		return iban.toLowerCase().replaceAll("(.{4})", "$1 ").trim();
	}

}
