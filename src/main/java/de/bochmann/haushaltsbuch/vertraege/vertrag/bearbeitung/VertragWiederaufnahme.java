package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.vertrag.Wiederaufnahme;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Kuendigungsfrist;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Wiederaufnahmeangabe;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Wiederaufnahmeregeln;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

/**
 * Angaben des Dialogs „Wieder aufnehmen“ für einen gekündigten oder beendeten Vertrag; Bedeutung der Felder und Wirkung
 * siehe {@code docs/api/vertraege.md}, Abschnitt „Wieder aufnehmen“. Die Vorbedingungen prüft
 * {@link Wiederaufnahmeregeln}, danach der Vertrag seine {@link Vertragsregeln}.
 */
record VertragWiederaufnahme(
		@NotNull Long version,
		@NotNull @PlausiblesDatum String datum,
		@PlausiblesDatum @Nullable String laufzeitende,
		@Nullable Verlaengerung verlaengerung,
		@Kuendigungsfrist @Nullable Integer kuendigungsfristMonate,
		@Preisbetrag @Nullable String betrag) implements Wiederaufnahmeangabe {

	/** Die Angaben für {@link Vertrag#wiederaufnehmen}, ohne {@code version}. */
	Wiederaufnahme wiederaufnahme() {
		return new Wiederaufnahme(datumAlsDatum(), laufzeitendeAlsDatum(), verlaengerung, kuendigungsfristMonate,
				Dezimalzahlen.wert(betrag));
	}

}
