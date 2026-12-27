package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.Testibans;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Dateien für Tests des Kontoimports: anonymisierte Umsatzanzeigen der ING als CSV aus der Bibliothek
 * Kontoauszug-Import ({@code src/test/resources/finanzen/kontoimport}) und daraus abgewandelte.
 */
public final class Kontoauszugdateien {

	/** Die IBAN in {@link #GIRO}, ein Konto der ING. */
	public static final String GIRO_IBAN = Testibans.deutsch(Testibans.ING, 137075030L);

	/**
	 * Girokonto im November 2026, mit Saldo: 8 Buchungen vom 02.11. bis 28.11., Anfangssaldo 250,00 €, Endsaldo
	 * 1.791,36 €.
	 */
	public static final String GIRO = "giro_mitsaldo.csv";

	/** Tagesgeld ohne Buchungen, andere IBAN als {@link #GIRO}. */
	public static final String TAGESGELD_LEER = "tagesgeld_leer.csv";

	private Kontoauszugdateien() {
	}

	public static byte[] datei(String name) {
		try (InputStream inhalt = Kontoauszugdateien.class.getResourceAsStream("/finanzen/kontoimport/" + name)) {
			if (inhalt == null) {
				throw new IllegalArgumentException("Testdatei fehlt: " + name);
			}
			return inhalt.readAllBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * {@link #GIRO} ohne Saldo, wie beim Export mit abgewähltem Saldo: ohne die Zeile {@code Saldo} im Kopf und ohne die
	 * Spalten {@code Saldo;Währung}.
	 */
	public static byte[] giroOhneSaldo() {
		String text = new String(datei(GIRO), StandardCharsets.ISO_8859_1);
		StringBuilder ohne = new StringBuilder();
		boolean buchungen = false;
		for (String zeile : text.split("\r?\n", -1)) {
			if (zeile.startsWith("Saldo;")) {
				continue;
			}
			if (zeile.startsWith("Buchung;")) {
				buchungen = true;
			}
			if (buchungen && !zeile.isEmpty()) {
				List<String> spalten = new ArrayList<>(List.of(zeile.split(";", -1)));
				spalten.remove(6);
				spalten.remove(6);
				zeile = String.join(";", spalten);
			}
			ohne.append(zeile).append('\n');
		}
		return ohne.toString().getBytes(StandardCharsets.ISO_8859_1);
	}

	/** {@link #GIRO} mit ersetztem Text, z.&nbsp;B. einer anderen Währung; im Zeichensatz der ING (ISO-8859-1). */
	public static byte[] giroMit(String alt, String neu) {
		String text = new String(datei(GIRO), StandardCharsets.ISO_8859_1);
		if (!text.contains(alt)) {
			throw new IllegalArgumentException("Nicht in der Datei: " + alt);
		}
		return text.replace(alt, neu).getBytes(StandardCharsets.ISO_8859_1);
	}

}
