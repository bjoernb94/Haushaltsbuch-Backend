package de.bochmann.haushaltsbuch.vertraege.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Abbuchung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Laufzeitberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsdaten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsstatus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Wiederaufnahmetermin;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Anzeigezeile;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisaenderung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preispunkt;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preiszeile;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Prognosepreis;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Alle berechneten Werte eines Vertrags zum Stichtag, siehe {@link Vertragsberechnung#werte}. Ein Wert ist
 * {@code null}, wenn eine Angabe dafür fehlt; beim gespeicherten Vertrag ist er es nur, wo auch die API {@code null}
 * kennt (z.&nbsp;B. kein Vertragsende).
 *
 * @param betrag der {@link Preisberechnung#aktuellerPreis aktuelle Preis}; braucht einen Preis
 * @param betragErrechnet ob {@code betrag} eine seit dem letzten Speichern fällige Stufe der Preissteigerung ist
 * @param preise die gespeicherte Preisliste mit dem Eintrag von {@code betrag}; ohne Preis leer
 * @param anzeigezeilen siehe {@link Preisberechnung#anzeigezeilen}; ohne Preis leer
 * @param kostenProMonat braucht Preis und Zahlweise
 * @param kostenImJahr braucht Preis, Zahlweise und {@code beginn}
 * @param abbuchungenImJahr die Abbuchungen, deren Summe {@code kostenImJahr} ist; leer ohne {@code kostenImJahr}
 * @param eigenerAnteilBetrag Anteil an {@code betrag}; nur bei einem Anteil unter 100&nbsp;% und mit Preis
 * @param eigenerAnteilProMonat nur bei einem Anteil unter 100&nbsp;% und mit {@code kostenProMonat}
 * @param eigenerAnteilImJahr nur bei einem Anteil unter 100&nbsp;% und mit {@code kostenImJahr}
 * @param einmalkosten Summe aller Einmalkosten; ohne Einträge 0, wenn es Preise gibt, ohne beides leer
 * @param vertragsende letzter Vertragstag ({@code gekuendigtZum} bzw. Laufzeitende ohne Verlängerung, das frühere);
 *        leer bei offenem Ende
 * @param aktuellerBeginn Beginn der letzten Phase, siehe {@link Vertragsdaten#aktuellerBeginn}; leer ohne Beginn
 * @param wiederaufnahme siehe {@link Laufzeitberechnung#wiederaufnahme}; leer, wenn nicht möglich
 */
public record Vertragswerte(
		Vertragsstatus status,
		@Nullable BigDecimal betrag,
		boolean betragErrechnet,
		List<Preiszeile> preise,
		List<Anzeigezeile> anzeigezeilen,
		@Nullable BigDecimal kostenProMonat,
		@Nullable BigDecimal kostenImJahr,
		List<Abbuchung> abbuchungenImJahr,
		boolean kostenImJahrMitPrognose,
		@Nullable BigDecimal eigenerAnteilBetrag,
		@Nullable BigDecimal eigenerAnteilProMonat,
		@Nullable BigDecimal eigenerAnteilImJahr,
		@Nullable BigDecimal einmalkosten,
		@Nullable LocalDate vertragsende,
		@Nullable LocalDate aktuellerBeginn,
		@Nullable Wiederaufnahmetermin wiederaufnahme,
		@Nullable Preisaenderung naechstePreisaenderung,
		List<Prognosepreis> prognose,
		List<Preispunkt> preisverlauf,
		Kuendigung kuendigung) {

	/**
	 * Für die Antwort: alle Beträge, die die API zeigt, mit den Nachkommastellen der Währung
	 * ({@link Geld#fuerAusgabe}, ADR 0037), z.&nbsp;B. {@code 12500} statt {@code 12500.00} in ISK.
	 */
	public Vertragswerte fuerAusgabe(int nachkommastellen) {
		return new Vertragswerte(status, Geld.fuerAusgabe(betrag, nachkommastellen), betragErrechnet,
				preise.stream().map(zeile -> zeile.fuerAusgabe(nachkommastellen)).toList(),
				anzeigezeilen.stream().map(zeile -> zeile.fuerAusgabe(nachkommastellen)).toList(),
				Geld.fuerAusgabe(kostenProMonat, nachkommastellen), Geld.fuerAusgabe(kostenImJahr, nachkommastellen),
				abbuchungenImJahr, kostenImJahrMitPrognose, Geld.fuerAusgabe(eigenerAnteilBetrag, nachkommastellen),
				Geld.fuerAusgabe(eigenerAnteilProMonat, nachkommastellen),
				Geld.fuerAusgabe(eigenerAnteilImJahr, nachkommastellen),
				Geld.fuerAusgabe(einmalkosten, nachkommastellen),
				vertragsende, aktuellerBeginn, wiederaufnahme,
				naechstePreisaenderung == null ? null : naechstePreisaenderung.fuerAusgabe(nachkommastellen),
				prognose.stream().map(preis -> preis.fuerAusgabe(nachkommastellen)).toList(),
				preisverlauf.stream().map(punkt -> punkt.fuerAusgabe(nachkommastellen)).toList(), kuendigung);
	}

}
