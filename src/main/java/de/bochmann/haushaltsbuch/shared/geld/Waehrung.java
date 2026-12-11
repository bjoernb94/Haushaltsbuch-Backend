package de.bochmann.haushaltsbuch.shared.geld;

/**
 * Die Währungen, die die Anwendung unterstützt, für den Haushalt wie für Fachobjekte (ADR 0030); vorerst nur EUR
 * (weitere mit Issue #30). In der OpenAPI ein benanntes Schema, aus dem die SPA die Liste bekommt. In Anfragen ist die
 * Währung trotzdem ein {@code String} mit {@link ErlaubteWaehrung}, damit ein unbekannter Wert ein Feldfehler wird;
 * deren Liste muss mit diesem Enum übereinstimmen (Test).
 */
public enum Waehrung {

	EUR;

	/** Die Währung zum ISO-Code aus einer geprüften Anfrage ({@link ErlaubteWaehrung}). */
	public static Waehrung aus(String code) {
		return valueOf(code);
	}

}
