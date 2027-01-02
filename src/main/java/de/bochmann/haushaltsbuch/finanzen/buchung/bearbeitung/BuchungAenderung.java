package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Angaben des Dialogs „Buchung bearbeiten“ (BU): die Felder wie in {@link BuchungAnfrage} ohne {@code kontostandDavor},
 * dazu {@code version}. Ein eigenes Schema, damit {@code version} Pflicht ist; die gemeinsamen Felder müssen mit
 * {@link BuchungAnfrage} übereinstimmen (Test). Anders als dort ist {@code name} nicht immer Pflicht: Bei einer
 * Buchung aus einem Auszug stellt ein leerer Name den der Bank wieder her (BU-4); bei einer von Hand prüft der
 * {@link BuchungService} ihn. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchung ändern“.
 */
record BuchungAenderung(
		@NotNull Long version,
		@NotNull Buchungsrichtung richtung,
		@NotNull @Buchungsbetrag String betrag,
		@NotNull @PlausiblesDatum String datum,
		@Size(max = Buchung.NAME) @Nullable String name,
		@Size(max = Buchung.VERWENDUNGSZWECK) @Nullable String verwendungszweck,
		@Nullable UUID kategorieId) implements Buchungsformular {
}
