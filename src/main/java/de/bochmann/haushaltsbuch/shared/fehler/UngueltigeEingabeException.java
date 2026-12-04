package de.bochmann.haushaltsbuch.shared.fehler;

import java.util.List;
import java.util.Map;

/**
 * Fachlich ungültige Angaben, die Bean Validation an der Anfrage nicht prüfen kann: 400 mit Code
 * {@value Probleme#VALIDIERUNG} und den {@link Verstoss Verstößen} in {@code felder}, genau wie bei {@code @Valid}. Die
 * SPA behandelt alle Fälle gleich.
 * <p>
 * Kommt aus einer Prüfung im Service (z.&nbsp;B. unbekannte oder fremde Kategorie, meist ein Verstoß) oder aus den
 * Aggregatregeln vor dem Speichern ({@code FachEntity#regelverstoesse}, alle Verstöße auf einmal).
 * {@code code} ist wie bei Constraints ein Name in PascalCase (z.&nbsp;B. {@code Unbekannt}), damit er sich in
 * {@code felder} nicht von Annotationsnamen wie {@code NotNull} unterscheidet.
 */
public class UngueltigeEingabeException extends RuntimeException {

	private final List<Verstoss> verstoesse;

	/**
	 * @param feld Pfad des Feldes im Request-Body wie bei {@code @Valid}, z.&nbsp;B. {@code kategorieId}
	 * @param code Name des Verstoßes in PascalCase, z.&nbsp;B. {@code Unbekannt}
	 * @param detail englische Beschreibung für Entwickler, z.&nbsp;B. {@code "Category 42 not found."}
	 */
	public UngueltigeEingabeException(String feld, String code, String detail) {
		this(feld, code, Map.of(), detail);
	}

	/** Wie {@link #UngueltigeEingabeException(String, String, String)}, mit Parametern für den Text der SPA. */
	public UngueltigeEingabeException(String feld, String code, Map<String, Object> parameter, String detail) {
		this(List.of(new Verstoss(feld, code, parameter)), detail);
	}

	/**
	 * Mehrere Verstöße auf einmal.
	 *
	 * @param detail englisch, ohne personenbezogene Daten (wird womöglich protokolliert)
	 */
	public UngueltigeEingabeException(List<Verstoss> verstoesse, String detail) {
		super(detail);
		if (verstoesse.isEmpty()) {
			throw new IllegalArgumentException("At least one violation is required.");
		}
		this.verstoesse = List.copyOf(verstoesse);
	}

	/** Nie leer. */
	public List<Verstoss> getVerstoesse() {
		return verstoesse;
	}

}
