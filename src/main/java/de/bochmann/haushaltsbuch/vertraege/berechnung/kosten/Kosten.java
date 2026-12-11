package de.bochmann.haushaltsbuch.vertraege.berechnung.kosten;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;

import java.math.BigDecimal;

/**
 * Ein Betrag auf Jahr und Monat umgerechnet (ADR 0011). Pro Jahr ist exakt (die Monate jeder Zahlweise teilen 12
 * ohne Rest); pro Monat wird aus dem Jahr gerundet. Summen über mehrere Verträge addieren daher die Jahreswerte
 * und runden erst am Ende. Umgerechnet, nicht abgebucht: Was im Kalenderjahr tatsächlich abgebucht wird, rechnet
 * {@link Kostenberechnung#kostenImJahr}.
 */
public final class Kosten {

	private Kosten() {
	}

	/** Exakt, ohne Rundung: Der Betrag mal eine ganze Zahl hat keine Nachkommastellen mehr als er selbst. */
	public static BigDecimal proJahr(BigDecimal betrag, Zahlweise zahlweise) {
		return Geld.normiert(betrag.multiply(BigDecimal.valueOf(12 / zahlweise.monate())));
	}

	/** @param nachkommastellen die der Währung, auf die gerundet wird */
	public static BigDecimal proMonat(BigDecimal betrag, Zahlweise zahlweise, int nachkommastellen) {
		return proMonat(proJahr(betrag, zahlweise), nachkommastellen);
	}

	/**
	 * Monatswert aus einem Jahreswert, z.&nbsp;B. einer Summe.
	 *
	 * @param nachkommastellen die der Währung, auf die gerundet wird
	 */
	public static BigDecimal proMonat(BigDecimal proJahr, int nachkommastellen) {
		return Geld.geteilt(proJahr, 12, nachkommastellen);
	}

}
