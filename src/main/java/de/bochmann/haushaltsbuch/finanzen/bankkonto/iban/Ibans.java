package de.bochmann.haushaltsbuch.finanzen.bankkonto.iban;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Bereinigen und Prüfen einer IBAN (KA-4). Eingegeben werden darf sie mit Leerzeichen und in Kleinbuchstaben,
 * gespeichert wird sie bereinigt.
 */
public final class Ibans {

	/** Länderkennung, zwei Prüfziffern und 1 bis 30 Zeichen Kontonummer, höchstens 34 Zeichen. */
	private static final Pattern FORM = Pattern.compile("^[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}$");

	private static final Pattern LEERRAUM = Pattern.compile("\\s+");

	/** Deutsche IBANs haben immer 22 Zeichen, nur Ziffern nach der Länderkennung. */
	private static final Pattern DEUTSCH = Pattern.compile("^DE[0-9]{20}$");

	private static final BigInteger SIEBENUNDNEUNZIG = BigInteger.valueOf(97);

	private Ibans() {
	}

	/** Ohne Leerraum, in Großbuchstaben. */
	public static String bereinigt(String iban) {
		return LEERRAUM.matcher(iban).replaceAll("").toUpperCase(Locale.ROOT);
	}

	/** Ob die bereinigte IBAN gültig ist: Form, bei {@code DE} 22 Zeichen, und die Prüfsumme (ISO 13616, Modulo 97). */
	public static boolean gueltig(String bereinigt) {
		if (!FORM.matcher(bereinigt).matches()) {
			return false;
		}
		if (bereinigt.startsWith("DE") && !DEUTSCH.matcher(bereinigt).matches()) {
			return false;
		}
		String umgestellt = bereinigt.substring(4) + bereinigt.substring(0, 4);
		var ziffern = new StringBuilder();
		for (char zeichen : umgestellt.toCharArray()) {
			// A = 10 … Z = 35, Ziffern bleiben.
			ziffern.append(Character.getNumericValue(zeichen));
		}
		return new BigInteger(ziffern.toString()).mod(SIEBENUNDNEUNZIG).intValue() == 1;
	}

}
