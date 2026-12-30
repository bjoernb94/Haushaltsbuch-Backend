package de.bochmann.haushaltsbuch.vertraege.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Abbuchung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Einmalkosten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Kosten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Kostenberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Laufzeitberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Anzeigezeile;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisaenderung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisherkunft;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preispunkt;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preiszeile;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Prognosepreis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Berechnete Angaben eines Vertrags zu einem Stichtag ({@code heute}): Status, Abbuchungen, Kosten im Jahr,
 * Preisänderung und Kündigung. Ohne Spring und ohne Uhr, damit Tests jeden Tag festlegen können; die Aufrufer geben
 * {@code LocalDate.now(clock)} mit.
 * <p>
 * Fassade über die Teilberechnungen: {@link #laufzeit()} (Status, Vertragsende, Kündigung), {@link #preise()}
 * (aktueller Preis, Preissteigerung, Prognose) und {@link #kosten()} (Abbuchungen und Kosten im Jahr). Sie hängen in
 * dieser Reihenfolge voneinander ab, nie umgekehrt.
 */
public class Vertragsberechnung {

	private final LocalDate heute;

	private final Laufzeitberechnung laufzeit;

	private final Preisberechnung preise;

	private final Kostenberechnung kosten;

	public Vertragsberechnung(LocalDate heute) {
		this.heute = heute;
		this.laufzeit = new Laufzeitberechnung(heute);
		this.preise = new Preisberechnung(laufzeit);
		this.kosten = new Kostenberechnung(laufzeit, preise);
	}

	/** Der Stichtag; sein Jahr ist das laufende Jahr für {@link Kostenberechnung#kostenImJahr}. */
	public LocalDate heute() {
		return heute;
	}

	public Laufzeitberechnung laufzeit() {
		return laufzeit;
	}

	public Preisberechnung preise() {
		return preise;
	}

	public Kostenberechnung kosten() {
		return kosten;
	}

	/**
	 * Alle berechneten Werte, für den gespeicherten Vertrag wie für die Vorschau (eine Berechnung für beide). Fehlt
	 * eine Angabe, bleiben die Werte leer, die sie brauchen; siehe {@link Vertragswerte}. Der Anteil wird auf die
	 * ungerundeten Werte angewendet (ADR 0011).
	 */
	public Vertragswerte werte(Berechnungsgrundlage grundlage) {
		var daten = grundlage.daten();
		var liste = grundlage.preise();
		var prognose = grundlage.prognose();
		var anteil = grundlage.anteil();
		int stellen = grundlage.nachkommastellen();
		BigDecimal betrag = null;
		boolean betragErrechnet = false;
		List<Preiszeile> preiszeilen = List.of();
		List<Anzeigezeile> anzeigezeilen = List.of();
		BigDecimal kostenProMonat = null;
		BigDecimal kostenImJahr = null;
		List<Abbuchung> abbuchungenImJahr = List.of();
		boolean mitPrognose = false;
		BigDecimal anteilBetrag = null;
		BigDecimal anteilProMonat = null;
		BigDecimal anteilImJahr = null;
		Preisaenderung naechstePreisaenderung = null;
		List<Prognosepreis> prognosepreise = List.of();
		List<Preispunkt> preisverlauf = List.of();
		if (liste != null) {
			Preis aktuell = preise.aktuellerEintrag(daten, liste, prognose);
			betrag = aktuell.betrag();
			betragErrechnet = aktuell.herkunft() == Preisherkunft.ERRECHNET;
			preiszeilen = preise.preiszeilen(daten, liste);
			anzeigezeilen = preise.anzeigezeilen(daten, liste, prognose);
			anteilBetrag = anteil.geteilt() ? Geld.gerundet(anteil.von(betrag), stellen) : null;
			naechstePreisaenderung = preise.naechstePreisaenderung(daten, liste, prognose).orElse(null);
			prognosepreise = preise.prognose(daten, liste, prognose);
			preisverlauf = preise.preisverlauf(daten, liste, prognose);
			if (daten.zahlweise() != null) {
				BigDecimal proJahr = Kosten.proJahr(betrag, daten.zahlweise());
				kostenProMonat = Kosten.proMonat(proJahr, stellen);
				anteilProMonat = anteil.geteilt() ? Kosten.proMonat(anteil.von(proJahr), stellen) : null;
				if (daten.beginn() != null) {
					abbuchungenImJahr = kosten.abbuchungenImJahr(daten, liste, prognose);
					kostenImJahr = abbuchungenImJahr.stream().map(Abbuchung::betrag).reduce(Geld.NULL, BigDecimal::add);
					mitPrognose = kosten.kostenImJahrMitPrognose(daten, liste, prognose);
					anteilImJahr = anteil.geteilt() ? Geld.gerundet(anteil.von(kostenImJahr), stellen) : null;
				}
			}
		}
		var einmalkosten = grundlage.einmalkosten();
		return new Vertragswerte(laufzeit.status(daten), betrag, betragErrechnet, preiszeilen, anzeigezeilen,
				kostenProMonat, kostenImJahr, abbuchungenImJahr, mitPrognose, anteilBetrag, anteilProMonat,
				anteilImJahr,
				liste != null || !einmalkosten.isEmpty() ? Einmalkosten.summe(einmalkosten) : null,
				laufzeit.vertragsende(daten).orElse(null), daten.aktuellerBeginn(),
				laufzeit.wiederaufnahme(daten).orElse(null), naechstePreisaenderung, prognosepreise, preisverlauf,
				laufzeit.kuendigung(daten));
	}

	/**
	 * Die Grundlage, wie sie nach dem Speichern wäre: die Preise ergänzt um die
	 * {@link Preisberechnung#faelligeStufen fälligen Stufen}, die Termine bis {@link Preisberechnung#faelligBis}
	 * betrachtet. Für die Vorschau, damit sie zeigt, was das Speichern anlegt.
	 */
	public Berechnungsgrundlage wieGespeichert(Berechnungsgrundlage grundlage) {
		if (grundlage.preise() == null) {
			return grundlage;
		}
		var liste = grundlage.preise()
				.mit(preise.faelligeStufen(grundlage.daten(), grundlage.preise(), grundlage.prognose()));
		var prognose = grundlage.prognose().steigerung() == null ? grundlage.prognose()
				: grundlage.prognose().betrachtetBis(preise.faelligBis(grundlage.daten()));
		return new Berechnungsgrundlage(grundlage.daten(), liste, prognose, grundlage.anteil(),
				grundlage.einmalkosten());
	}

}
