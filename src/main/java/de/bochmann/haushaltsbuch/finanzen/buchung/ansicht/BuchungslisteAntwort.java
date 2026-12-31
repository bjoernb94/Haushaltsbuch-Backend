package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.time.YearMonth;
import java.util.List;

/**
 * Die Buchungen eines Kontos in einem Monat oder die Treffer einer Suche, nach Monaten (KO-2, KO-12). Bedeutung der
 * Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchungen auflisten“.
 *
 * @param waehrung die Währung aller Beträge, einmal für die ganze Liste
 */
public record BuchungslisteAntwort(Waehrung waehrung, List<BuchungsmonatAntwort> monate,
		@Nullable YearMonth ersterMonat, @Nullable YearMonth letzterMonat, YearMonth laufenderMonat,
		List<YearMonth> monateMitBuchungen, boolean weitereTreffer) {

	public BuchungslisteAntwort {
		monate = List.copyOf(monate);
		monateMitBuchungen = List.copyOf(monateMitBuchungen);
	}

	BuchungslisteAntwort(Waehrung waehrung, List<BuchungsmonatAntwort> monate, Buchungsliste.Monatswahl wahl,
			boolean weitereTreffer) {
		this(waehrung, monate, wahl.erster(), wahl.letzter(), wahl.laufender(), wahl.mitBuchungen(), weitereTreffer);
	}

}
