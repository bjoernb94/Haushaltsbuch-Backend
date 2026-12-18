package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechungsart;

import java.time.LocalDate;

/**
 * Eine Unterbrechung, wie die Vorschau sie mitschickt ({@code VertragVorschauUnterbrechung}); die Regeln über die Liste
 * ({@link Vertragsregeln}) prüfen sie. Gespeicherte Unterbrechungen legt nur die Wiederaufnahme an.
 */
public interface Unterbrechungsangabe {

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String von();

	default LocalDate vonAlsDatum() {
		return Datumswerte.wert(von());
	}

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String bis();

	default LocalDate bisAlsDatum() {
		return Datumswerte.wert(bis());
	}

	Unterbrechungsart art();

	/** Ohne {@code von}, {@code bis} oder {@code art} unvollständig: Die Vorschau ignoriert die Zeile. */
	default boolean vollstaendig() {
		return von() != null && bis() != null && art() != null;
	}

	default Unterbrechung unterbrechung() {
		return new Unterbrechung(vonAlsDatum(), bisAlsDatum(), art());
	}

}
