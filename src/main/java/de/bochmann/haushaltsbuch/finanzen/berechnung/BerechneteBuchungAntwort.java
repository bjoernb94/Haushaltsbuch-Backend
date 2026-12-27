package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Werte für den Info-Knopf an Anfangsbestand und Ausgleich, ohne fertige Texte; dieselben in der Liste des Kontos
 * und in der Import-Vorschau. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Berechnete Buchungen“.
 */
public record BerechneteBuchungAntwort(
		Berechnungsgrund grund,
		@Nullable LocalDate fehltVon,
		@Nullable LocalDate fehltBis,
		@Nullable BigDecimal saldoDavor,
		@Nullable BigDecimal saldoDanach,
		@Nullable String datei) {

	public static BerechneteBuchungAntwort aus(Herleitung herleitung, Waehrung waehrung) {
		return new BerechneteBuchungAntwort(herleitung.grund(), herleitung.fehltVon(), herleitung.fehltBis(),
				betrag(herleitung.saldoDavor(), waehrung), betrag(herleitung.saldoDanach(), waehrung),
				herleitung.datei());
	}

	private static @Nullable BigDecimal betrag(@Nullable BigDecimal wert, Waehrung waehrung) {
		return wert == null ? null : Geld.fuerAusgabe(wert, waehrung.nachkommastellen());
	}

}
