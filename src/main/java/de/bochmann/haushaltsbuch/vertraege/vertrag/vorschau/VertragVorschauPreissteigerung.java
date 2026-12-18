package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Steigerungsangabe;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Steigerungsprozent;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Preissteigerung in der Vorschau: geprüft wie {@code VertragPreissteigerungAnfrage}, aber ohne Pflicht und ohne
 * {@code PassenderWert} ({@link Vertragsregeln.Regeldaten#entwurf}). Ist sie unvollständig, rechnet die Vorschau keine Prognose (siehe
 * {@link Steigerungsangabe#regel}).
 */
public record VertragVorschauPreissteigerung(
		@Nullable Steigerungsart art,
		@Steigerungsprozent @Nullable String prozent,
		@Preisbetrag @Nullable String betrag,
		@Nullable Erhoehungsrhythmus rhythmus,
		@PlausiblesDatum @Nullable String naechsteAm) implements Steigerungsangabe {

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

}
