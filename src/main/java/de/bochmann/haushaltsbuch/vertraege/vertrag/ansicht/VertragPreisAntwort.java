package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preiszeile;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preiszeilenart;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ein Eintrag der Preisliste in der Antwort; Felder siehe {@code docs/api/vertraege.md}, Abschnitt „Preise“. */
public record VertragPreisAntwort(LocalDate gueltigAb, BigDecimal betrag, Preiszeilenart art, boolean automatisch) {

	static VertragPreisAntwort aus(Preiszeile preis) {
		return new VertragPreisAntwort(preis.gueltigAb(), preis.betrag(), preis.art(), preis.automatisch());
	}

}
