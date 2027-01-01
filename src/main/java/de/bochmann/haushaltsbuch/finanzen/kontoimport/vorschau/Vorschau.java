package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Herleitung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandbestaetigung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.NichtGefundenAuswahl;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Was die {@link Vorschauberechnung} ergibt, ohne IDs und ungerundet; daraus wird {@code ansicht.KontoimportVorschauAntwort}.
 * Dateien stehen als Stelle in der Liste der Dateien, wie sie hochgeladen wurden, gespeicherte Buchungen mit ihrer
 * ID. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Import-Vorschau“.
 */
public record Vorschau(
		int neueBuchungen,
		int schonVorhanden,
		int vervollstaendigteBuchungen,
		@Nullable LocalDate von,
		@Nullable LocalDate bis,
		@Nullable BigDecimal kontostandDanach,
		@Nullable LocalDate stand,
		@Nullable BigDecimal kontostandLautAuszug,
		@Nullable AbweichungVomAuszug abweichungVomAuszug,
		boolean kontostandBleibt,
		int dateienGelesen,
		int dateienGesamt,
		@Nullable Kontostandfrage kontostand,
		List<Ausgelassen> ausgelassen,
		List<Dateidubletten> dubletten,
		List<NichtGefunden> nichtGefunden,
		List<Ergaenzt> ergaenzt,
		List<Jahr> jahre) {

	public Vorschau {
		ausgelassen = List.copyOf(ausgelassen);
		dubletten = List.copyOf(dubletten);
		nichtGefunden = List.copyOf(nichtGefunden);
		ergaenzt = List.copyOf(ergaenzt);
		jahre = List.copyOf(jahre);
	}

	/**
	 * Warum der Kontostand danach vom Kontostand laut Auszug abweicht.
	 *
	 * @param betrag Kontostand danach minus Kontostand laut Auszug, nie 0
	 * @param weitereVonHand Buchungen von Hand, die in keinem Auszug stehen und nicht unter „nicht gefunden“
	 */
	public record AbweichungVomAuszug(BigDecimal betrag, int weitereVonHand) {
	}

	public record Kontostandfrage(
			Kontostandfrageart art,
			LocalDate datum,
			@Nullable BigDecimal berechnet,
			@Nullable LocalDate fehltVon,
			@Nullable LocalDate fehltBis,
			boolean antwortPflicht,
			@Nullable Kontostandbestaetigung antwort,
			@Nullable BigDecimal betrag,
			boolean beantwortet) {
	}

	public record Ausgelassen(int datei, Dateiergebnis grund, @Nullable LocalDate fehltVon, @Nullable LocalDate fehltBis) {
	}

	/**
	 * Die Dubletten einer Datei.
	 *
	 * @param einzeln die gespeicherte Auswahl einzelner Dubletten, nach Stelle
	 * @param eintraege alle Dubletten der Datei, nach Stelle
	 */
	public record Dateidubletten(int datei, int buchungen, int dubletten, Dateiauswahl auswahl, boolean nurDubletten,
			boolean einzelnGewaehlt, List<Einzeln> einzeln, List<Dublette> eintraege) {

		public Dateidubletten {
			einzeln = List.copyOf(einzeln);
			eintraege = List.copyOf(eintraege);
		}

	}

	public record Einzeln(int position, Dublettenauswahl auswahl) {
	}

	/** @param name der Name laut Bank */
	public record Dublette(int position, LocalDate datum, BigDecimal betrag, @Nullable String name,
			@Nullable String verwendungszweck, Treffer treffer, Dublettenauswahl auswahl, Gegenstueck gegenstueck) {
	}

	/**
	 * Eine gespeicherte Buchung ({@code buchung} und {@code herkunft}) oder eine Zeile einer anderen Datei
	 * ({@code datei} und {@code position}).
	 */
	public record Gegenstueck(@Nullable UUID buchung, @Nullable Buchungsherkunft herkunft, @Nullable Integer datei,
			@Nullable Integer position, LocalDate datum, @Nullable String name, @Nullable String nameLautBank,
			@Nullable String verwendungszweck) {
	}

	public record NichtGefunden(UUID buchung, LocalDate datum, BigDecimal betrag, @Nullable String name,
			@Nullable String verwendungszweck, NichtGefundenAuswahl auswahl) {
	}

	/** Ein Anfangsbestand oder Ausgleich, der neu ist oder sich ändert. */
	public record Ergaenzt(Buchungsherkunft art, LocalDate datum, @Nullable BigDecimal betrag, Herleitung herleitung,
			@Nullable KontostandAm bisher) {
	}

	/** @param jahr {@code null} für Dateien ohne Tag */
	public record Jahr(@Nullable Integer jahr, int dateien, int buchungen, List<Jahresdatei> eintraege) {

		public Jahr {
			eintraege = List.copyOf(eintraege);
		}

	}

	public record Jahresdatei(int datei, int buchungen, Dateiergebnis ergebnis) {
	}

}
