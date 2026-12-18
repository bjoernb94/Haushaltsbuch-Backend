package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Berechnungsgrundlage;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Anteil;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsdaten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisliste;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisprognose;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Die Angaben, aus denen die Berechnung rechnet: Teil der {@code Vertragsangaben} und die Anfrage der Vorschau
 * ({@code VertragVorschauAnfrage}). {@link #daten} und {@link #grundlage} bereinigen sie für beide gleich, damit die
 * Vorschau dasselbe ergibt wie der gespeicherte Vertrag. Die Regeln über mehrere Felder
 * ({@link Vertragsregeln}) prüfen beide.
 */
public interface Berechnungsangaben {

	/**
	 * ISO-Code der Währung aller Beträge, geprüft mit {@code ErlaubteWaehrung}. Die Vorschau setzt ohne Angabe die des
	 * Haushalts ein; fehlt er trotzdem (nur in Tests), rechnet sie mit {@link Geld#NACHKOMMASTELLEN}.
	 */
	String waehrung();

	/** Die Nachkommastellen der {@link #waehrung}, auf die die Berechnung rundet und die die Regeln prüfen. */
	default int nachkommastellen() {
		return waehrung() == null ? Geld.NACHKOMMASTELLEN : Waehrung.aus(waehrung()).nachkommastellen();
	}

	List<? extends Preisangabe> preise();

	Zahlweise zahlweise();

	/** Dezimal-String, geprüft mit {@link Anteil}. */
	String anteilProzent();

	default BigDecimal anteilProzentAlsZahl() {
		return Dezimalzahlen.wert(anteilProzent());
	}

	List<? extends Einmalkostenangabe> einmalkosten();

	Steigerungsangabe preissteigerung();

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String preisgarantieBis();

	default LocalDate preisgarantieBisAlsDatum() {
		return Datumswerte.wert(preisgarantieBis());
	}

	/**
	 * Wie in der Antwort; nur die Vorschau bekommt ihn (die SPA schickt ihn unverändert zurück), beim Speichern zählt
	 * der gespeicherte Wert. Leer bei einem neuen Vertrag.
	 */
	default @Nullable String preissteigerungBetrachtetBis() {
		return null;
	}

	default @Nullable LocalDate preissteigerungBetrachtetBisAlsDatum() {
		return Datumswerte.wert(preissteigerungBetrachtetBis());
	}

	/**
	 * Die Unterbrechungen, mit denen die Berechnung rechnet; nur die Vorschau bekommt sie (die verbleibenden aus dem
	 * Formular), beim Speichern zählen die gespeicherten. Sortiert nach {@code von}; leer bei einem neuen Vertrag.
	 */
	default List<Unterbrechung> unterbrechungenFuerBerechnung() {
		return List.of();
	}

	Boolean kuendbar();

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String beginn();

	default LocalDate beginnAlsDatum() {
		return Datumswerte.wert(beginn());
	}

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String laufzeitende();

	default LocalDate laufzeitendeAlsDatum() {
		return Datumswerte.wert(laufzeitende());
	}

	Verlaengerung verlaengerung();

	Integer kuendigungsfristMonate();

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String gekuendigtZum();

	default LocalDate gekuendigtZumAlsDatum() {
		return Datumswerte.wert(gekuendigtZum());
	}

	/**
	 * Bereinigt: Ein nicht kündbarer Vertrag hat weder Verlängerung noch Kündigungsfrist; Beginn und Laufzeitende
	 * bleiben (#67).
	 */
	default Vertragsdaten daten() {
		boolean kuendbar = kuendbar();
		return new Vertragsdaten(zahlweise(), kuendbar, beginnAlsDatum(), laufzeitendeAlsDatum(),
				kuendbar ? verlaengerung() : null, kuendbar ? kuendigungsfristMonate() : null, gekuendigtZumAlsDatum(),
				unterbrechungenFuerBerechnung());
	}

	/**
	 * Für die Berechnung, nur mit vollständigen Zeilen; beim Speichern sind ohnehin alle vollständig. Ohne
	 * {@code beginn} (nur in der Vorschau) ohne Preise: Der erste gilt ab dem Beginn, ohne ihn rechneten spätere
	 * Preise rückwirkend.
	 */
	default Berechnungsgrundlage grundlage() {
		List<Preis> preise = preise() == null || beginn() == null ? List.of() : preise().stream()
				.filter(Objects::nonNull).filter(Preisangabe::vollstaendig).<Preis>map(Preisangabe::preis).toList();
		List<? extends Einmalkostenangabe> einmalkosten = einmalkosten() == null ? List.of() : einmalkosten();
		return new Berechnungsgrundlage(daten(), preise.isEmpty() ? null : new Preisliste(preise),
				new Preisprognose(preissteigerung() == null ? null : preissteigerung().regel(),
						preisgarantieBisAlsDatum(), preissteigerungBetrachtetBisAlsDatum(), nachkommastellen()),
				Anteil.aus(anteilProzentAlsZahl()),
				einmalkosten.stream().filter(Objects::nonNull).filter(Einmalkostenangabe::vollstaendig)
						.map(Einmalkostenangabe::einmalkostenFuerBerechnung).toList());
	}

}
