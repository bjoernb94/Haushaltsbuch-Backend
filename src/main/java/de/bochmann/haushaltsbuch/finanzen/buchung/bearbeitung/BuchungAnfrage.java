package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontostandbetrag;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Angaben des Dialogs „Buchung erfassen“ (BE). Bedeutung und Regeln der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Buchung erfassen“. Ob {@code kontostandDavor} Pflicht ist und ob das Datum passt, hängt am Konto und an „heute“, ob
 * die Kategorie passt, am Katalog; das prüft der {@link BuchungService}.
 */
record BuchungAnfrage(
		@NotNull Buchungsrichtung richtung,
		@NotNull @Buchungsbetrag String betrag,
		@NotNull @PlausiblesDatum String datum,
		@NotNull @Size(max = Buchung.NAME) String name,
		@Size(max = Buchung.VERWENDUNGSZWECK) @Nullable String verwendungszweck,
		@Nullable UUID kategorieId,
		@Kontostandbetrag @Nullable String kontostandDavor) implements Buchungsformular {
}
