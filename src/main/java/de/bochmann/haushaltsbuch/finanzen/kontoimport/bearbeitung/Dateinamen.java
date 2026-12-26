package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import org.jspecify.annotations.Nullable;

import java.util.regex.Pattern;

/**
 * Der Name einer hochgeladenen Datei, wie ihn der Browser schickt. Er wird nur angezeigt und nie als Pfad verwendet,
 * die Datei liegt in der Datenbank; bereinigt wird er trotzdem, weil er in Fehlermeldungen der SPA erscheint.
 */
final class Dateinamen {

	/** Wie die Spalte; längere werden am Ende gekürzt. */
	static final int LAENGE = KontoimportDatei.NAME;

	/** Steuerzeichen und Leerraum außer dem Leerzeichen, auch Zeilenumbrüche. */
	private static final Pattern STEUERZEICHEN = Pattern.compile(
			"[\\p{Cntrl}\\p{Zl}\\p{Zp}\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069]");

	private Dateinamen() {
	}

	/**
	 * Ohne Pfad (manche Browser schicken ihn mit), ohne Steuerzeichen und Zeichen, die die Schreibrichtung ändern,
	 * getrimmt und höchstens {@value #LAENGE} Zeichen lang.
	 *
	 * @return {@code null}, wenn nichts übrig bleibt
	 */
	static @Nullable String bereinigt(@Nullable String name) {
		if (name == null) {
			return null;
		}
		String ohnePfad = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
		String bereinigt = STEUERZEICHEN.matcher(ohnePfad).replaceAll("").strip();
		if (bereinigt.isEmpty()) {
			return null;
		}
		if (bereinigt.length() <= LAENGE) {
			return bereinigt;
		}
		// Nicht mitten in einem Ersatzpaar (z. B. Emoji) kürzen.
		int ende = Character.isHighSurrogate(bereinigt.charAt(LAENGE - 1)) ? LAENGE - 1 : LAENGE;
		return bereinigt.substring(0, ende).strip();
	}

}
