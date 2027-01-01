package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragsberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragswerte;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsstatus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Wiederaufnahmetermin;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Anzeigezeile;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisaenderung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preispunkt;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Prognosepreis;
import de.bochmann.haushaltsbuch.vertraege.kategorie.VertragKategorieAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.Vertrag;
import de.bochmann.haushaltsbuch.vertraege.vertrag.Zahlungsweg;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Ein Vertrag mit den gespeicherten Angaben (wie in {@link VertragAnfrage}, Kategorie als Objekt) und den berechneten
 * in {@code berechnet}. Bedeutung der Felder, auch welche die SPA beim Ändern zurückschickt:
 * {@code docs/api/vertraege.md}, Abschnitt „Antwort“.
 */
public record VertragAntwort(
		UUID id,
		long version,
		String anbieter,
		@Nullable String bezeichnung,
		VertragKategorieAntwort kategorie,
		@Nullable String vertragsnummer,
		Waehrung waehrung,
		BigDecimal betrag,
		boolean betragErrechnet,
		List<VertragPreisAntwort> preise,
		Zahlweise zahlweise,
		@Nullable Zahlungsweg zahlungsweg,
		@Nullable BigDecimal anteilProzent,
		List<VertragEinmalkostenAntwort> einmalkosten,
		@Nullable VertragPreissteigerungAntwort preissteigerung,
		@Nullable LocalDate preisgarantieBis,
		@Nullable LocalDate preissteigerungBetrachtetBis,
		boolean erinnerungSonderkuendigung,
		boolean kuendbar,
		LocalDate beginn,
		@Nullable LocalDate laufzeitende,
		@Nullable Verlaengerung verlaengerung,
		@Nullable Integer kuendigungsfristMonate,
		@Nullable LocalDate gekuendigtZum,
		@Nullable String notiz,
		List<VertragUnterbrechungAntwort> unterbrechungen,
		VertragBerechnet berechnet) {

	/**
	 * Zum Stichtag berechnet, ändert sich also mit der Zeit; Felder siehe {@code docs/api/vertraege.md}, Abschnitt
	 * „Antwort“.
	 */
	public record VertragBerechnet(
			Vertragsstatus status,
			BigDecimal kostenProMonat,
			BigDecimal kostenImJahr,
			boolean kostenImJahrMitPrognose,
			int jahr,
			@Nullable VertragEigenerAnteil eigenerAnteil,
			BigDecimal einmalkosten,
			@Nullable LocalDate vertragsende,
			LocalDate aktuellerBeginn,
			@Nullable Wiederaufnahmetermin wiederaufnahme,
			@Nullable Preisaenderung naechstePreisaenderung,
			List<Anzeigezeile> preiszeilen,
			List<Prognosepreis> prognose,
			List<Preispunkt> preisverlauf,
			Kuendigung kuendigung) {
	}

	/** {@code berechnet.eigenerAnteil}, siehe {@code docs/api/vertraege.md}, Abschnitt „Antwort“. */
	public record VertragEigenerAnteil(BigDecimal betrag, BigDecimal kostenProMonat, BigDecimal kostenImJahr) {
	}

	/**
	 * {@code betrag} siehe {@link Vertragsberechnung#aktuellerPreis}; {@code kategorie} ist die des Vertrags aus dem
	 * Katalog ({@link VertragAnsicht#antwort}).
	 */
	static VertragAntwort aus(Vertrag vertrag, VertragKategorieAntwort kategorie, Vertragsberechnung berechnung) {
		return aus(vertrag, kategorie, berechnung.werte(vertrag.grundlage()), berechnung.heute().getYear());
	}

	/**
	 * Mit schon berechneten {@code werte} zur {@link Vertrag#grundlage}; {@code jahr} wie {@code berechnet.jahr}.
	 * Beträge mit den Nachkommastellen der Währung ({@link Vertragswerte#fuerAusgabe}).
	 */
	static VertragAntwort aus(Vertrag vertrag, VertragKategorieAntwort kategorie, Vertragswerte berechneteWerte,
			int jahr) {
		int stellen = vertrag.getWaehrung().nachkommastellen();
		var werte = berechneteWerte.fuerAusgabe(stellen);
		// Gespeichert ist alles vollständig, die Werte also gesetzt, wo die API keine null kennt.
		var berechnet = new VertragBerechnet(
				werte.status(),
				werte.kostenProMonat(),
				werte.kostenImJahr(),
				werte.kostenImJahrMitPrognose(),
				jahr,
				werte.eigenerAnteilBetrag() != null
						? new VertragEigenerAnteil(werte.eigenerAnteilBetrag(), werte.eigenerAnteilProMonat(),
						werte.eigenerAnteilImJahr())
						: null,
				werte.einmalkosten(),
				werte.vertragsende(),
				werte.aktuellerBeginn(),
				werte.wiederaufnahme(),
				werte.naechstePreisaenderung(),
				werte.anzeigezeilen(),
				werte.prognose(),
				werte.preisverlauf(),
				werte.kuendigung());
		return new VertragAntwort(vertrag.getId(), vertrag.getVersion(), vertrag.getAnbieter(),
				vertrag.getBezeichnung(), kategorie, vertrag.getVertragsnummer(),
				vertrag.getWaehrung(), werte.betrag(), werte.betragErrechnet(), werte.preise().stream().map(VertragPreisAntwort::aus).toList(), vertrag.getZahlweise(), vertrag.getZahlungsweg(),
				vertrag.getAnteilProzent(),
				vertrag.getEinmalkosten().stream().map(eintrag -> VertragEinmalkostenAntwort.aus(eintrag, stellen))
						.toList(),
				VertragPreissteigerungAntwort.aus(vertrag.getPreissteigerung(), stellen), vertrag.getPreisgarantieBis(),
				vertrag.getPreissteigerungBetrachtetBis(),
				vertrag.isErinnerungSonderkuendigung(), vertrag.isKuendbar(), vertrag.getBeginn(), vertrag.getLaufzeitende(), vertrag.getVerlaengerung(),
				vertrag.getKuendigungsfristMonate(), vertrag.getGekuendigtZum(), vertrag.getNotiz(),
				vertrag.getUnterbrechungen().stream().map(VertragUnterbrechungAntwort::aus).toList(), berechnet);
	}

}
