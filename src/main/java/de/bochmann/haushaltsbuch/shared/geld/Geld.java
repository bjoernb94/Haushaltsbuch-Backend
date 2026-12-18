package de.bochmann.haushaltsbuch.shared.geld;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Rechnen mit Geldwerten ohne Währung (ADR 0030): Innerhalb eines Fachobjekts sind Beträge reine Zahlen, die Währung
 * steht einmal am Objekt. Gerechnet wird ungerundet; gerundet ({@link #RUNDUNG}) nur, wo ein Betrag entsteht oder
 * ausgegeben wird (ADR 0011), und zwar auf die Nachkommastellen der Währung ({@link Waehrung#nachkommastellen()}),
 * deshalb nehmen die rundenden Methoden sie mit. Beträge über mehrere Objekte sind {@link Betrag}.
 * <ul>
 *   <li><b>Datenbank:</b> {@code NUMERIC(19, 2)} für alle Währungen; Werte haben immer zwei Nachkommastellen
 *   ({@link #normiert}), auch gerundete einer Währung ohne (ISK: {@code 12500.00}).</li>
 *   <li><b>Anfrage:</b> Wertfelder sind Dezimal-Strings ({@code shared.dezimal.Dezimalzahl}, ADR 0037), Preise
 *   u.&nbsp;ä. mit {@link Preisbetrag} (dazu {@code @Digits(integer = Geld.VORKOMMASTELLEN, fraction =
 *   Geld.NACHKOMMASTELLEN)} und {@code @Positive}); die Stellen der Währung prüft die Aggregatregel des Objekts
 *   ({@link Nachkommastellen}).</li>
 *   <li><b>Antwort:</b> Dezimal-Strings ({@code shared.dezimal.DezimalzahlAusgabe}) mit den Nachkommastellen der
 *   Währung ({@link #fuerAusgabe}).</li>
 * </ul>
 */
public final class Geld {

	/** Höchstens, in allen Währungen (die meisten haben so viele); passend zu {@code NUMERIC(19, 2)}. */
	public static final int NACHKOMMASTELLEN = 2;

	/** Passend zu {@code NUMERIC(19, 2)}. */
	public static final int VORKOMMASTELLEN = 17;

	/** Kaufmännisch: 2,345 → 2,35. */
	public static final RoundingMode RUNDUNG = RoundingMode.HALF_UP;

	/** 0 mit den Nachkommastellen, z.&nbsp;B. als Anfang einer Summe. */
	public static final BigDecimal NULL = BigDecimal.ZERO.setScale(NACHKOMMASTELLEN);

	private Geld() {
	}

	/**
	 * Ergänzt fehlende Nachkommastellen (12.3 → 12.30), damit gleiche Werte gleich sind (auch nach dem Laden aus der
	 * Datenbank). Mehr Nachkommastellen werden nicht gerundet: Eingaben lehnt dann die Validierung ab, Berechnungen
	 * runden selbst. {@code null} bleibt {@code null}.
	 */
	public static BigDecimal normiert(BigDecimal wert) {
		return wert != null && wert.scale() < NACHKOMMASTELLEN ? wert.setScale(NACHKOMMASTELLEN) : wert;
	}

	/**
	 * Für Antworten (ADR 0037): genau mit {@code nachkommastellen}, denen der Währung, z.&nbsp;B. 12.5 → 12.50 in EUR,
	 * 12500.00 → 12500 in ISK. Ohne Rundung: Eingaben haben nach den Regeln nicht mehr Stellen, berechnete Werte sind
	 * schon gerundet; hat ein Wert doch mehr, bleibt er, wie er ist. {@code null} bleibt {@code null}.
	 */
	public static BigDecimal fuerAusgabe(BigDecimal wert, int nachkommastellen) {
		return wert != null && hatHoechstens(wert, nachkommastellen) ? wert.setScale(nachkommastellen) : wert;
	}

	/**
	 * Ein ungerundetes Zwischenergebnis kaufmännisch auf {@code nachkommastellen} gerundet, {@link #normiert normiert}
	 * (bei 0 Stellen: 2,5 → 3.00).
	 */
	public static BigDecimal gerundet(BigDecimal wert, int nachkommastellen) {
		return normiert(wert.setScale(nachkommastellen, RUNDUNG));
	}

	/** Z.&nbsp;B. für Zinsen oder eine prozentuale Erhöhung; das Ergebnis wird kaufmännisch gerundet. */
	public static BigDecimal mal(BigDecimal wert, BigDecimal faktor, int nachkommastellen) {
		return gerundet(wert.multiply(faktor), nachkommastellen);
	}

	/** Z.&nbsp;B. Monatswert aus einem Jahreswert; das Ergebnis wird kaufmännisch gerundet. */
	public static BigDecimal geteilt(BigDecimal wert, int teiler, int nachkommastellen) {
		return normiert(wert.divide(BigDecimal.valueOf(teiler), nachkommastellen, RUNDUNG));
	}

	/** Ob der Wert höchstens {@code nachkommastellen} hat; Nullen am Ende zählen nicht (12.50 hat eine). */
	public static boolean hatHoechstens(BigDecimal wert, int nachkommastellen) {
		return wert.stripTrailingZeros().scale() <= nachkommastellen;
	}

}
