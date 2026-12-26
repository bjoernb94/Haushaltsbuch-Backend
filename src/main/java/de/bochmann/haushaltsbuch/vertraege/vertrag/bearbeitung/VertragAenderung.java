package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.vertrag.Zahlungsweg;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Anteil;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Feldlaengen;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Kuendigungsfrist;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Angaben des Formulars „Vertrag bearbeiten“: alle Felder wie in {@link VertragAnfrage} plus die {@code version} aus
 * der Antwort, gegen die der Service prüft, ob inzwischen jemand anderes geändert hat. Ein eigenes Schema, damit
 * {@code version} in der OpenAPI Pflicht ist und beim Anlegen nicht auftaucht; die Feldliste muss mit
 * {@link VertragAnfrage} übereinstimmen. Dazu kommen am Ende {@code unterbrechungIds}. Bedeutung der Felder:
 * {@code docs/api/vertraege.md}, Abschnitt „Vertrag ändern“.
 *
 * @param unterbrechungIds Pflicht, auch leer, damit ein {@code PUT} ohne das Feld die Unterbrechungen nicht still
 *        löscht
 */
record VertragAenderung(
		@NotNull Long version,
		@NotNull @Size(max = Feldlaengen.ANBIETER) String anbieter,
		@Size(max = Feldlaengen.BEZEICHNUNG) @Nullable String bezeichnung,
		@NotNull UUID kategorieId,
		@Size(max = Feldlaengen.VERTRAGSNUMMER) @Nullable String vertragsnummer,
		@NotNull @ErlaubteWaehrung String waehrung,
		@NotEmpty @Size(max = Preisangabe.HOECHSTENS)
		List<@NotNull @Valid VertragPreisAnfrage> preise,
		@NotNull Zahlweise zahlweise,
		@Nullable Zahlungsweg zahlungsweg,
		@Anteil @Nullable String anteilProzent,
		@NotNull @Size(max = Feldlaengen.EINMALKOSTEN) List<@NotNull @Valid VertragEinmalkostenAnfrage> einmalkosten,
		@Valid @Nullable VertragPreissteigerungAnfrage preissteigerung,
		@PlausiblesDatum @Nullable String preisgarantieBis,
		@NotNull Boolean erinnerungSonderkuendigung,
		@NotNull Boolean kuendbar,
		@NotNull @PlausiblesDatum String beginn,
		@PlausiblesDatum @Nullable String laufzeitende,
		@Nullable Verlaengerung verlaengerung,
		@Kuendigungsfrist @Nullable Integer kuendigungsfristMonate,
		@PlausiblesDatum @Nullable String gekuendigtZum,
		@Size(max = Feldlaengen.NOTIZ) @Nullable String notiz,
		@NotNull List<@NotNull UUID> unterbrechungIds) implements Vertragsformular {
}
