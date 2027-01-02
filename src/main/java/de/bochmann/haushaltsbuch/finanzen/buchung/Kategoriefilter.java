package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Der Filter nach Kategorie in den Buchungen eines Kontos (AN-15): die Buchungen einer Kategorie oder die offenen.
 * Regeln: {@code docs/api/finanzen.md}, Abschnitt „Buchungen auflisten“.
 *
 * @param kategorieId die Kategorie; {@code null} für die offenen Buchungen ({@value #OHNE})
 */
public record Kategoriefilter(@Nullable UUID kategorieId) {

	/** Der Wert des Parameters für die offenen Buchungen. */
	public static final String OHNE = "OHNE";

	/** {@value #OHNE} oder eine UUID; leer zählt nicht. */
	public static final String MUSTER = "^(" + OHNE
			+ "|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})?$";

	/** Steht für keine Kategorie in der Abfrage, wenn nach den offenen gefiltert wird. */
	static final UUID KEINE = new UUID(0, 0);

	/**
	 * @param wert der Parameter in der Form {@link #MUSTER}
	 * @return {@code null} ohne Filter
	 */
	public static @Nullable Kategoriefilter aus(@Nullable String wert) {
		if (wert == null || wert.isEmpty()) {
			return null;
		}
		return new Kategoriefilter(OHNE.equals(wert) ? null : UUID.fromString(wert));
	}

	/** Ob nach den offenen Buchungen gefiltert wird. */
	public boolean ohneKategorie() {
		return kategorieId == null;
	}

	/** Ob eine Buchung mit dieser Kategorie ein Treffer ist; {@code null} heißt offen. */
	public boolean passt(@Nullable UUID kategorieIdDerBuchung) {
		return Objects.equals(kategorieId, kategorieIdDerBuchung);
	}

}
