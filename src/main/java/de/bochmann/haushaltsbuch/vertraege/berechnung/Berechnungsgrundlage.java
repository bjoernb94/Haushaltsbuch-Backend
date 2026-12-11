package de.bochmann.haushaltsbuch.vertraege.berechnung;

import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Anteil;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Einmalkosten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsdaten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisliste;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisprognose;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Alles, woraus {@link Vertragsberechnung#werte} rechnet: beim gespeicherten Vertrag vollständig, in der Vorschau
 * eines halb ausgefüllten Formulars mit Lücken.
 *
 * @param preise leer, wenn noch kein Preis vollständig ist
 * @param einmalkosten nur vollständige Einträge
 */
public record Berechnungsgrundlage(
		Vertragsdaten daten,
		@Nullable Preisliste preise,
		Preisprognose prognose,
		Anteil anteil,
		List<Einmalkosten> einmalkosten) {

	/**
	 * Die der Währung des Vertrags; auf sie rundet die Berechnung (Anteile, Kosten pro Monat, Stufen). Sie steht an der
	 * {@link Preisprognose}, weil die Stufen auch ohne Grundlage gerechnet werden.
	 */
	public int nachkommastellen() {
		return prognose.nachkommastellen();
	}

}
