package de.bochmann.haushaltsbuch.vertraege.berechnung.kosten;

import de.bochmann.haushaltsbuch.shared.geld.Geld;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Einmalige Kosten eines Vertrags, z.&nbsp;B. eine Anschlussgebühr. Sie zählen nicht zu den laufenden Kosten
 * ({@code kostenProMonat}, {@code kostenImJahr}). Die Summen sind exakt (Beträge mit zwei Nachkommastellen).
 */
public record Einmalkosten(LocalDate faelligAm, BigDecimal betrag) {

	public Einmalkosten {
		betrag = Geld.normiert(betrag);
	}

	/** Summe aller Einträge; ohne Einträge 0. */
	public static BigDecimal summe(List<Einmalkosten> eintraege) {
		return eintraege.stream()
				.map(Einmalkosten::betrag)
				.reduce(Geld.NULL, BigDecimal::add);
	}

	/** Die im Kalenderjahr {@code jahr} fälligen Einträge. */
	public static List<Einmalkosten> imJahr(List<Einmalkosten> eintraege, int jahr) {
		return eintraege.stream().filter(eintrag -> eintrag.faelligAm().getYear() == jahr).toList();
	}

}
