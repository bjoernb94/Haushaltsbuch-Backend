package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Werte für den Info-Knopf an Anfangsbestand und Ausgleich, ohne fertige Texte. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Berechnete Buchungen“. Ausgleiche und Auszüge kommen mit #323 und #325
 * dazu; bis dahin gibt es nur den Grund {@link Berechnungsgrund#EINGEGEBENER_KONTOSTAND}.
 */
public record BerechneteBuchungAntwort(
		Berechnungsgrund grund,
		@Nullable LocalDate fehltVon,
		@Nullable LocalDate fehltBis,
		@Nullable BigDecimal saldoDavor,
		@Nullable BigDecimal saldoDanach,
		@Nullable String datei) {

	public static BerechneteBuchungAntwort ausEingegebenemKontostand() {
		return new BerechneteBuchungAntwort(Berechnungsgrund.EINGEGEBENER_KONTOSTAND, null, null, null, null, null);
	}

}
