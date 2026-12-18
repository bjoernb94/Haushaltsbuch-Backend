package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.shared.geld.ErlaubteWaehrung;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Anteil;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Berechnungsangaben;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Feldlaengen;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Kuendigungsfrist;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Die Formularwerte für die Vorschau; Bedeutung der Felder, was fehlen darf und welche Zeilen sie ignoriert:
 * {@code docs/api/vertraege.md}, Abschnitt „Vorschau“. Feldregeln wie in {@code VertragAnfrage}, aber außer
 * {@code kuendbar} ohne Pflicht, weil das Formular noch halb ausgefüllt sein kann; Regeln über mehrere Felder prüft der
 * Service ({@link Vertragsregeln}), damit die Vorschau nichts für Werte zeigt, die sich nicht speichern lassen.
 */
public record VertragVorschauAnfrage(
		@ErlaubteWaehrung @Nullable String waehrung,
		@Size(max = Preisangabe.HOECHSTENS)
		@Nullable List<@Valid VertragVorschauPreis> preise,
		@Nullable Zahlweise zahlweise,
		@Anteil @Nullable String anteilProzent,
		@Size(max = Feldlaengen.EINMALKOSTEN) @Nullable List<@Valid VertragVorschauEinmalkosten> einmalkosten,
		@Valid @Nullable VertragVorschauPreissteigerung preissteigerung,
		@PlausiblesDatum @Nullable String preisgarantieBis,
		@PlausiblesDatum @Nullable String preissteigerungBetrachtetBis,
		@NotNull Boolean kuendbar,
		@PlausiblesDatum @Nullable String beginn,
		@PlausiblesDatum @Nullable String laufzeitende,
		@Nullable Verlaengerung verlaengerung,
		@Kuendigungsfrist @Nullable Integer kuendigungsfristMonate,
		@PlausiblesDatum @Nullable String gekuendigtZum,
		@Size(max = Feldlaengen.UNTERBRECHUNGEN) @Nullable List<@Valid VertragVorschauUnterbrechung> unterbrechungen)
		implements Berechnungsangaben {

	/**
	 * Die Angaben für die {@link Vertragsregeln} als {@link Vertragsregeln.Regeldaten#entwurf Entwurf}, mit den
	 * Positionen der Anfrage; unvollständige Zeilen als {@code null}, damit keine Regel sie prüft.
	 */
	Vertragsregeln.Regeldaten regeldaten() {
		return new Vertragsregeln.Regeldaten(beginnAlsDatum(), laufzeitendeAlsDatum(), gekuendigtZumAlsDatum(), daten().vertragsende().orElse(null),
				preise == null ? List.of() : preise.stream()
						.map(preis -> preis != null && preis.vollstaendig() ? preis.preis() : null).toList(),
				preissteigerung,
				unterbrechungen == null ? List.of() : unterbrechungen.stream()
						.map(unterbrechung -> unterbrechung != null && unterbrechung.vollstaendig()
								? unterbrechung.unterbrechung() : null).toList(),
				einmalkosten == null ? List.of() : einmalkosten.stream()
						.map(eintrag -> eintrag == null ? null : eintrag.betragAlsZahl()).toList(),
				waehrung == null ? null : Waehrung.aus(waehrung),
				true);
	}

	/** Dieselben Formularwerte in {@code waehrung}. */
	VertragVorschauAnfrage mitWaehrung(String waehrung) {
		return new VertragVorschauAnfrage(waehrung, preise, zahlweise, anteilProzent, einmalkosten, preissteigerung,
				preisgarantieBis, preissteigerungBetrachtetBis, kuendbar, beginn, laufzeitende, verlaengerung,
				kuendigungsfristMonate, gekuendigtZum, unterbrechungen);
	}

	/** Nur die vollständigen, sortiert nach {@code von}. */
	@Override
	public List<Unterbrechung> unterbrechungenFuerBerechnung() {
		return unterbrechungen == null ? List.of() : unterbrechungen.stream().filter(Objects::nonNull)
				.filter(VertragVorschauUnterbrechung::vollstaendig).map(VertragVorschauUnterbrechung::unterbrechung)
				.sorted(Comparator.comparing(Unterbrechung::von))
				.toList();
	}

}
