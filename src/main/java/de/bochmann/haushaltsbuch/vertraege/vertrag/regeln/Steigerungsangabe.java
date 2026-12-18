package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preissteigerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Die Regel „Preis steigt regelmäßig“, beim Speichern ({@code VertragPreissteigerungAnfrage}) wie in der Vorschau
 * ({@code VertragVorschauPreissteigerung}).
 */
public interface Steigerungsangabe {

	Steigerungsart art();

	/** In der Anfrage ein Dezimal-String ({@link Steigerungsprozent}), hier sein Wert. */
	BigDecimal prozentAlsZahl();

	/** In der Anfrage ein Dezimal-String ({@code Preisbetrag}), hier sein Wert. */
	BigDecimal betragAlsZahl();

	Erhoehungsrhythmus rhythmus();

	/** In der Anfrage ein Datum als String ({@code PlausiblesDatum}), hier sein Wert. */
	LocalDate naechsteAmAlsDatum();

	/**
	 * Die Regel für die Berechnung; leer, wenn sie unvollständig ist (Art, Rhythmus, nächste Erhöhung oder der Wert zur
	 * Art fehlt). Der Wert der anderen Art zählt nicht.
	 */
	default @Nullable Preissteigerung regel() {
		if (art() == null || rhythmus() == null || naechsteAmAlsDatum() == null) {
			return null;
		}
		return switch (art()) {
			case PROZENT -> prozentAlsZahl() == null ? null
					: new Preissteigerung(art(), prozentAlsZahl(), null, rhythmus(), naechsteAmAlsDatum());
			case BETRAG ->
					betragAlsZahl() == null ? null
							: new Preissteigerung(art(), null, betragAlsZahl(), rhythmus(), naechsteAmAlsDatum());
		};
	}

}
