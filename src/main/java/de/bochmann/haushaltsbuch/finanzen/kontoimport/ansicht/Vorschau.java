package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Herleitung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandantwort;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Was die {@link Vorschauberechnung} ergibt, ohne IDs und ungerundet; daraus wird {@link KontoimportVorschauAntwort}.
 * Dateien stehen als Stelle in der Liste der Dateien, wie sie hochgeladen wurden. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Import-Vorschau“.
 */
record Vorschau(
		int neueBuchungen,
		int schonVorhanden,
		@Nullable LocalDate von,
		@Nullable LocalDate bis,
		@Nullable BigDecimal kontostandDanach,
		int dateienGelesen,
		int dateienGesamt,
		@Nullable Kontostandfrage kontostand,
		List<Ausgelassen> ausgelassen,
		List<Ergaenzt> ergaenzt,
		List<Jahr> jahre) {

	Vorschau {
		ausgelassen = List.copyOf(ausgelassen);
		ergaenzt = List.copyOf(ergaenzt);
		jahre = List.copyOf(jahre);
	}

	record Kontostandfrage(
			Kontostandfrageart art,
			LocalDate datum,
			@Nullable BigDecimal berechnet,
			@Nullable LocalDate fehltVon,
			@Nullable LocalDate fehltBis,
			boolean antwortPflicht,
			@Nullable Kontostandantwort antwort,
			@Nullable BigDecimal betrag,
			boolean beantwortet) {
	}

	record Ausgelassen(int datei, Dateiergebnis grund, @Nullable LocalDate fehltVon, @Nullable LocalDate fehltBis) {
	}

	/** Ein Anfangsbestand oder Ausgleich, der neu ist oder sich ändert. */
	record Ergaenzt(Buchungsherkunft art, LocalDate datum, @Nullable BigDecimal betrag, Herleitung herleitung,
			@Nullable KontostandAm bisher) {
	}

	/** @param jahr {@code null} für Dateien ohne Tag */
	record Jahr(@Nullable Integer jahr, int dateien, int buchungen, List<Jahresdatei> eintraege) {

		Jahr {
			eintraege = List.copyOf(eintraege);
		}

	}

	record Jahresdatei(int datei, int buchungen, Dateiergebnis ergebnis) {
	}

}
