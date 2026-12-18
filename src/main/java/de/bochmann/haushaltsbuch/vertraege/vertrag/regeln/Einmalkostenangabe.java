package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Einmalkosten;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine Zeile der Einmalkosten, beim Speichern ({@code VertragEinmalkostenAnfrage}) wie in der Vorschau
 * ({@code VertragVorschauEinmalkosten}).
 */
public interface Einmalkostenangabe {

	String bezeichnung();

	/** Dezimal-String, geprüft mit {@code Preisbetrag}. */
	String betrag();

	default BigDecimal betragAlsZahl() {
		return Dezimalzahlen.wert(betrag());
	}

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String faelligAm();

	default LocalDate faelligAmAlsDatum() {
		return Datumswerte.wert(faelligAm());
	}

	/** Ohne Bezeichnung, Betrag oder Fälligkeit unvollständig: Die Vorschau ignoriert die Zeile. */
	default boolean vollstaendig() {
		return bezeichnung() != null && betrag() != null && faelligAm() != null;
	}

	default Einmalkosten einmalkostenFuerBerechnung() {
		return new Einmalkosten(faelligAmAlsDatum(), betragAlsZahl());
	}

}
