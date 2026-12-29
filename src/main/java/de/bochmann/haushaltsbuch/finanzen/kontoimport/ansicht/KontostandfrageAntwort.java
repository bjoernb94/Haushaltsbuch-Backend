package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandbestaetigung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Kontostandfrageart;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Frage nach dem Kontostand in der Vorschau (KS-3, KS-13). Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Import-Vorschau“.
 */
public record KontostandfrageAntwort(
		Kontostandfrageart art,
		LocalDate datum,
		@Nullable BigDecimal berechnet,
		@Nullable LocalDate fehltVon,
		@Nullable LocalDate fehltBis,
		boolean antwortPflicht,
		@Nullable Kontostandbestaetigung antwort,
		@Nullable BigDecimal betrag,
		boolean beantwortet) {

	static KontostandfrageAntwort aus(Vorschau.Kontostandfrage frage, Waehrung waehrung) {
		return new KontostandfrageAntwort(frage.art(), frage.datum(),
				KontoimportVorschauAntwort.betrag(frage.berechnet(), waehrung), frage.fehltVon(), frage.fehltBis(),
				frage.antwortPflicht(), frage.antwort(), KontoimportVorschauAntwort.betrag(frage.betrag(), waehrung),
				frage.beantwortet());
	}

}
