package de.bochmann.haushaltsbuch.shared.zeit;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Datumswerte in Anfragen als String (ADR 0038): ein {@code String} mit {@link Datum} (meist über
 * {@link PlausiblesDatum}), den Wert liefert {@link #wert}. In Antworten bleiben sie {@code LocalDate}.
 */
public final class Datumswerte {

	/** Die Form, wie {@link Datum#muster()}: {@code JJJJ-MM-TT}. */
	public static final String MUSTER = "^[0-9]{4}-[0-9]{2}-[0-9]{2}$";

	private static final Pattern FORM = Pattern.compile(MUSTER);

	private Datumswerte() {
	}

	/** Ob {@code text} ein Datum in der Form {@link #MUSTER} ist, das es gibt ({@code 2026-02-30} nicht). */
	public static boolean gueltig(String text) {
		if (!FORM.matcher(text).matches()) {
			return false;
		}
		try {
			// ISO_LOCAL_DATE löst streng auf: kein 30. Februar, kein Tag 00.
			LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE);
			return true;
		}
		catch (DateTimeParseException e) {
			return false;
		}
	}

	/**
	 * Der Wert eines geprüften Felds mit {@link Datum}; {@code null} bleibt {@code null}.
	 *
	 * @throws DateTimeParseException wenn er nicht geprüft wurde und ungültig ist
	 */
	public static LocalDate wert(String text) {
		return text == null ? null : LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE);
	}

}
