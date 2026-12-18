package de.bochmann.haushaltsbuch.nutzer.konto;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;

/**
 * Format des Kontos für Datum, Zahlen und Beträge in den Clients (ADR 0036), in der API als BCP-47-Tag
 * ({@link #tag()}), in der Datenbank als Name der Konstante. Das Backend wertet es nie aus. In der OpenAPI ein
 * benanntes Schema; in Anfragen ein {@code String} mit {@link ErlaubtesFormat}, wie bei {@link Sprache}.
 */
public enum Format {

	DE_DE("de-DE"), EN_GB("en-GB"), EN_US("en-US");

	private final String tag;

	Format(String tag) {
		this.tag = tag;
	}

	@JsonValue
	public String tag() {
		return tag;
	}

	/** Das Format zum Tag aus einer geprüften Anfrage ({@link ErlaubtesFormat}). */
	public static Format aus(String tag) {
		return Arrays.stream(values())
				.filter(format -> format.tag.equals(tag))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown format " + tag + "."));
	}

}
