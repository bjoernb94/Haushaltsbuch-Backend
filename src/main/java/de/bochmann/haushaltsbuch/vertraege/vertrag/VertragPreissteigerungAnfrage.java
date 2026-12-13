package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Steigerungsangabe;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Steigerungsprozent;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Regel „Preis steigt regelmäßig“ beim Anlegen und Ändern. Ob der Wert zur Art passt, prüft
 * {@link Vertragsregeln} am Vertrag.
 *
 * @param prozent nur bei {@link Steigerungsart#PROZENT}, z.&nbsp;B. 2,5
 * @param betrag nur bei {@link Steigerungsart#BETRAG}, in der Währung des Vertrags
 * @param naechsteAm Datum der nächsten Erhöhung, Anker im Rhythmus wie {@code beginn} für die Abbuchungen; darf vergangen sein
 */
record VertragPreissteigerungAnfrage(
		@NotNull Steigerungsart art,
		@Steigerungsprozent @Nullable BigDecimal prozent,
		@Preisbetrag @Nullable BigDecimal betrag,
		@NotNull Erhoehungsrhythmus rhythmus,
		@NotNull @PlausiblesDatum LocalDate naechsteAm) implements Steigerungsangabe {

	/** Mit fester Nachkommastelle wie aus der Datenbank (2.5 → 2.50), damit die Antwort beim Anlegen dieselbe ist. */
	VertragPreissteigerung preissteigerung() {
		return new VertragPreissteigerung(art, prozent != null ? prozent.setScale(2) : null, betrag, rhythmus,
				naechsteAm);
	}

}
