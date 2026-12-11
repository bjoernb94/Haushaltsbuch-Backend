package de.bochmann.haushaltsbuch.shared.geld;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Die Regel {@code Nachkommastellen} für die Aggregatregeln aller Fachobjekte mit Beträgen (ADR 0024, ADR 0030): Ein
 * Betrag hat höchstens so viele Nachkommastellen wie die Währung des Objekts ({@link Waehrung#nachkommastellen()}),
 * z.&nbsp;B. keine bei {@code ISK}. Eine Feldregel kann das nicht prüfen, weil die Währung ein anderes Feld ist; die
 * Feldregel {@code Digits} begrenzt vorher auf {@link Geld#NACHKOMMASTELLEN}. Parameter {@code stellen}, für alle
 * Module dieselbe Bedeutung.
 * <p>
 * Wechselt ein Objekt seine Währung, passt {@link Waehrungswechsel} die Beträge vorher an, die Regel schlägt dann nicht
 * an.
 */
public final class Nachkommastellen {

	public static final String CODE = "Nachkommastellen";

	private Nachkommastellen() {
	}

	/**
	 * Hängt einen Verstoß an {@code pfad} an, wenn {@code wert} zu viele Stellen hat; ein fehlender Wert ist keiner
	 * (das prüfen die Feldregeln).
	 */
	public static void pruefe(String pfad, BigDecimal wert, Waehrung waehrung, List<Verstoss> verstoesse) {
		if (wert != null && !Geld.hatHoechstens(wert, waehrung.nachkommastellen())) {
			verstoesse.add(new Verstoss(pfad, CODE, Map.of("stellen", waehrung.nachkommastellen())));
		}
	}

}
