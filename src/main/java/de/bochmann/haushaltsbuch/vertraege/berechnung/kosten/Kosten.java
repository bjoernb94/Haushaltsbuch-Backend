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

	public static BigDecimal proJahr(BigDecimal betrag, Zahlweise zahlweise) {
		return Geld.mal(betrag, BigDecimal.valueOf(12 / zahlweise.monate()));
	}

	public static BigDecimal proMonat(BigDecimal betrag, Zahlweise zahlweise) {
		return proMonat(proJahr(betrag, zahlweise));
	}

	/** Monatswert aus einem Jahreswert, z.&nbsp;B. einer Summe. */
	public static BigDecimal proMonat(BigDecimal proJahr) {
		return Geld.geteilt(proJahr, 12);
	}

}
