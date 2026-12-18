package de.bochmann.haushaltsbuch.nutzer.konto;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;

/**
 * Sprache des Kontos (ADR 0036), in der API als BCP-47-Tag ({@link #tag()}), in der Datenbank als Name der Konstante.
 * In der OpenAPI ein benanntes Schema, aus dem die SPA die Liste bekommt. In Anfragen ist die Sprache trotzdem ein
 * {@code String} mit {@link ErlaubteSprache}, damit ein unbekannter Wert ein Feldfehler wird; deren Liste muss mit
 * diesem Enum übereinstimmen (Test).
 */
public enum Sprache {

	DE("de"), EN("en");

	private final String tag;

	Sprache(String tag) {
		this.tag = tag;
	}

	@JsonValue
	public String tag() {
		return tag;
	}

	/** Die Sprache zum Tag aus einer geprüften Anfrage ({@link ErlaubteSprache}). */
	public static Sprache aus(String tag) {
		return Arrays.stream(values())
				.filter(sprache -> sprache.tag.equals(tag))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown language " + tag + "."));
	}

}
