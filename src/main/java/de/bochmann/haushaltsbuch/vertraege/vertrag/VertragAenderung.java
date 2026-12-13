package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Anteil;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Feldlaengen;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Kuendigungsfrist;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Angaben des Formulars „Vertrag bearbeiten“: alle Felder wie in {@link VertragAnfrage} (dort ihre
 * Bedeutung) plus die {@code version} aus der Antwort, gegen die der Service prüft, ob inzwischen
 * jemand anderes geändert hat. Ein eigenes Schema, damit {@code version} in der OpenAPI Pflicht ist
 * und beim Anlegen nicht auftaucht; die Feldliste muss mit {@link VertragAnfrage} übereinstimmen. Dazu kommen
 * am Ende {@code unterbrechungIds}.
 *
 * @param unterbrechungIds die IDs der Unterbrechungen, die bleiben sollen (auch leer); fehlende werden gelöscht.
 *        Pflicht, damit ein {@code PUT} ohne das Feld sie nicht still löscht. Neue entstehen nur über die
 *        Wiederaufnahme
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
		@Anteil @Nullable BigDecimal anteilProzent,
		@NotNull @Size(max = Feldlaengen.EINMALKOSTEN) List<@NotNull @Valid VertragEinmalkostenAnfrage> einmalkosten,
		@Valid @Nullable VertragPreissteigerungAnfrage preissteigerung,
		@PlausiblesDatum @Nullable LocalDate preisgarantieBis,
		@NotNull Boolean erinnerungSonderkuendigung,
		@NotNull Boolean kuendbar,
		@NotNull @PlausiblesDatum LocalDate beginn,
		@PlausiblesDatum @Nullable LocalDate laufzeitende,
		@Nullable Verlaengerung verlaengerung,
		@Kuendigungsfrist @Nullable Integer kuendigungsfristMonate,
		@PlausiblesDatum @Nullable LocalDate gekuendigtZum,
		@Size(max = Feldlaengen.NOTIZ) @Nullable String notiz,
		@NotNull List<@NotNull UUID> unterbrechungIds) implements Vertragsangaben {
}
