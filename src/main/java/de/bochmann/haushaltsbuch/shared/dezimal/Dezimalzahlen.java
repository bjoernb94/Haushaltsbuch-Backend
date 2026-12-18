package de.bochmann.haushaltsbuch.shared.dezimal;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Dezimalwerte als Dezimal-String in der API (ADR 0037): in Anfragen ein {@code String} mit {@link Dezimalzahl}, in
 * Antworten ein {@code BigDecimal}, den {@link DezimalzahlAusgabe} als String schreibt.
 * <p>
 * Die Feldregeln {@code Digits}, {@code DecimalMin}, {@code DecimalMax} und {@code Positive} gelten in Anfragen
 * deshalb für Strings. Hibernate Validator prüft sie dort schon, ein String, der keine Zahl ist, verstieße aber gegen
 * jede; die Prüfungen hier ersetzen seine für {@code String} (spezieller als seine für {@code CharSequence}, angemeldet
 * in {@code META-INF/services/jakarta.validation.ConstraintValidator}) und lassen einen solchen String durch, damit er
 * nur den Feldfehler {@code Dezimalzahl} bekommt.
 */
public final class Dezimalzahlen {

	/** Die kanonische Form, wie {@link Dezimalzahl#muster()}. */
	public static final String MUSTER = "^-?[0-9]+(\\.[0-9]+)?$";

	private static final Pattern KANONISCH = Pattern.compile(MUSTER);

	private Dezimalzahlen() {
	}

	/** Ob {@code text} eine Dezimalzahl in kanonischer Form ist. */
	public static boolean gueltig(String text) {
		return KANONISCH.matcher(text).matches();
	}

	/**
	 * Der Wert eines geprüften Felds mit {@link Dezimalzahl}, mit den Nachkommastellen wie geschrieben
	 * ({@code "12.50"} → 12.50); {@code null} bleibt {@code null}.
	 *
	 * @throws NumberFormatException wenn er nicht geprüft wurde und ungültig ist
	 */
	public static BigDecimal wert(String text) {
		return text == null ? null : new BigDecimal(text);
	}

	private static BigDecimal zahl(String text) {
		return text != null && gueltig(text) ? new BigDecimal(text) : null;
	}

	/** {@code Digits} wie für Zahlen: Nullen am Ende zählen nicht als Nachkommastellen. */
	public static class DigitsPruefung implements ConstraintValidator<Digits, String> {

		private int vorkomma;

		private int nachkomma;

		@Override
		public void initialize(Digits regel) {
			vorkomma = regel.integer();
			nachkomma = regel.fraction();
		}

		@Override
		public boolean isValid(String text, ConstraintValidatorContext context) {
			BigDecimal zahl = zahl(text);
			if (zahl == null) {
				return true;
			}
			BigDecimal ohneNullen = zahl.stripTrailingZeros();
			int stellenVorKomma = ohneNullen.precision() - ohneNullen.scale();
			int stellenNachKomma = Math.max(ohneNullen.scale(), 0);
			return stellenVorKomma <= vorkomma && stellenNachKomma <= nachkomma;
		}

	}

	public static class DecimalMinPruefung implements ConstraintValidator<DecimalMin, String> {

		private BigDecimal grenze;

		private boolean einschliesslich;

		@Override
		public void initialize(DecimalMin regel) {
			grenze = new BigDecimal(regel.value());
			einschliesslich = regel.inclusive();
		}

		@Override
		public boolean isValid(String text, ConstraintValidatorContext context) {
			BigDecimal zahl = zahl(text);
			if (zahl == null) {
				return true;
			}
			int vergleich = zahl.compareTo(grenze);
			return einschliesslich ? vergleich >= 0 : vergleich > 0;
		}

	}

	public static class DecimalMaxPruefung implements ConstraintValidator<DecimalMax, String> {

		private BigDecimal grenze;

		private boolean einschliesslich;

		@Override
		public void initialize(DecimalMax regel) {
			grenze = new BigDecimal(regel.value());
			einschliesslich = regel.inclusive();
		}

		@Override
		public boolean isValid(String text, ConstraintValidatorContext context) {
			BigDecimal zahl = zahl(text);
			if (zahl == null) {
				return true;
			}
			int vergleich = zahl.compareTo(grenze);
			return einschliesslich ? vergleich <= 0 : vergleich < 0;
		}

	}

	public static class PositivePruefung implements ConstraintValidator<Positive, String> {

		@Override
		public boolean isValid(String text, ConstraintValidatorContext context) {
			BigDecimal zahl = zahl(text);
			return zahl == null || zahl.signum() > 0;
		}

	}

}
