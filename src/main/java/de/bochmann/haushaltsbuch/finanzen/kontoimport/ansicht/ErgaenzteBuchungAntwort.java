package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.BerechneteBuchungAntwort;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Anfangsbestand oder Ausgleich unter „Automatisch ergänzt“. Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Import-Vorschau“.
 */
public record ErgaenzteBuchungAntwort(
		Buchungsherkunft herkunft,
		LocalDate datum,
		@Nullable BigDecimal betrag,
		BerechneteBuchungAntwort berechnung,
		@Nullable LocalDate bisherDatum,
		@Nullable BigDecimal bisherBetrag) {

	static ErgaenzteBuchungAntwort aus(Vorschau.Ergaenzt ergaenzt, Waehrung waehrung) {
		var bisher = ergaenzt.bisher();
		return new ErgaenzteBuchungAntwort(ergaenzt.art(), ergaenzt.datum(),
				KontoimportVorschauAntwort.betrag(ergaenzt.betrag(), waehrung),
				BerechneteBuchungAntwort.aus(ergaenzt.herleitung(), waehrung), bisher == null ? null : bisher.datum(),
				bisher == null ? null : KontoimportVorschauAntwort.betrag(bisher.betrag(), waehrung));
	}

}
