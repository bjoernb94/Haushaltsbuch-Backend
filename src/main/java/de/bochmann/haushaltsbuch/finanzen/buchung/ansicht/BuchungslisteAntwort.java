package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Die Buchungen eines Kontos in einem Monat oder die Treffer einer Suche, nach Monaten (KO-2, KO-12), auch mit einem
 * Filter nach Kategorie (AN-15). Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchungen
 * auflisten“.
 *
 * @param waehrung die Währung aller Beträge, einmal für die ganze Liste
 */
public record BuchungslisteAntwort(Waehrung waehrung, List<BuchungsmonatAntwort> monate,
		@Nullable YearMonth ersterMonat, @Nullable YearMonth letzterMonat, YearMonth laufenderMonat,
		List<YearMonth> monateMitBuchungen, boolean weitereTreffer, long anzahlOhneKategorie,
		List<UUID> kategorienImKonto) {

	public BuchungslisteAntwort {
		monate = List.copyOf(monate);
		monateMitBuchungen = List.copyOf(monateMitBuchungen);
		kategorienImKonto = List.copyOf(kategorienImKonto);
	}

	BuchungslisteAntwort(Waehrung waehrung, List<BuchungsmonatAntwort> monate, Buchungsliste.Monatswahl wahl,
			boolean weitereTreffer, Kategorienstand kategorien) {
		this(waehrung, monate, wahl.erster(), wahl.letzter(), wahl.laufender(), wahl.mitBuchungen(), weitereTreffer,
				kategorien.anzahlOhneKategorie(), kategorien.kategorienImKonto());
	}

	/** Was im ganzen Konto gilt, unabhängig von Monat, Filter und Suche. */
	record Kategorienstand(long anzahlOhneKategorie, List<UUID> kategorienImKonto) {
	}

}
