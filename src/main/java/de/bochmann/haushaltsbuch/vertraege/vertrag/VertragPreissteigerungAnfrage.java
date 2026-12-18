package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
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
 * Die Regel „Preis steigt regelmäßig“ beim Anlegen und Ändern; Felder siehe {@code docs/api/vertraege.md}, Abschnitt
 * „Preissteigerung“. Ob der Wert zur Art passt, prüft {@link Vertragsregeln} am Vertrag.
 */
record VertragPreissteigerungAnfrage(
		@NotNull Steigerungsart art,
		@Steigerungsprozent @Nullable String prozent,
		@Preisbetrag @Nullable String betrag,
		@NotNull Erhoehungsrhythmus rhythmus,
		@NotNull @PlausiblesDatum String naechsteAm) implements Steigerungsangabe {

	@Override
	public BigDecimal prozentAlsZahl() {
		return Dezimalzahlen.wert(prozent);
	}

	@Override
	public BigDecimal betragAlsZahl() {
		return Dezimalzahlen.wert(betrag);
	}

	@Override
	public LocalDate naechsteAmAlsDatum() {
		return Datumswerte.wert(naechsteAm);
	}

	/** Mit fester Nachkommastelle wie aus der Datenbank (2.5 → 2.50), damit die Antwort beim Anlegen dieselbe ist. */
	VertragPreissteigerung preissteigerung() {
		return new VertragPreissteigerung(art, prozent != null ? prozentAlsZahl().setScale(2) : null, betragAlsZahl(),
				rhythmus, naechsteAmAlsDatum());
	}

}
