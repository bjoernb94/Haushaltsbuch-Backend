package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrungswechsel;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisherkunft;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Ein Eintrag der Preisliste, als Zeile in {@code vertrag_preis} gespeichert. In der API
 * {@code bearbeitung.VertragPreisAnfrage} bzw. {@code ansicht.VertragPreisAntwort}.
 *
 * @param gueltigAb ab diesem Tag gilt der Preis; beim ersten Eintrag der Vertragsbeginn
 * @param automatisch eine beim Speichern angelegte Stufe der Preissteigerung (ADR 0022)
 */
@Embeddable
record VertragPreis(
		@Column(name = "gueltig_ab")
		LocalDate gueltigAb,
		@Column(name = "betrag", precision = 19, scale = Geld.NACHKOMMASTELLEN)
		BigDecimal betrag,
		@Column(name = "automatisch")
		boolean automatisch) {

	/** Mit den Nachkommastellen ({@link Geld#normiert}), damit derselbe Preis aus Anfrage und Datenbank gleich ist. */
	VertragPreis {
		betrag = Geld.normiert(betrag);
	}

	/**
	 * Der zu speichernde Eintrag. Automatisch bleibt er nur, wenn es ihn mit gleichem Datum und Betrag schon als
	 * automatischen gibt; hat der Nutzer ihn geändert (oder kennt das Backend ihn nicht), ist er eingetragen.
	 *
	 * @param bisher die gespeicherten Preise des Vertrags; beim Anlegen leer
	 */
	static VertragPreis aus(Preisangabe angabe, List<VertragPreis> bisher) {
		var preis = new VertragPreis(angabe.gueltigAbAlsDatum(), angabe.betragAlsZahl(), true);
		boolean bestaetigt = Boolean.TRUE.equals(angabe.automatisch()) && bisher.contains(preis);
		return new VertragPreis(angabe.gueltigAbAlsDatum(), angabe.betragAlsZahl(), bestaetigt);
	}

	/** Eine fällige Stufe, die das Speichern anlegt. */
	static VertragPreis stufe(Preis preis) {
		return new VertragPreis(preis.gueltigAb(), preis.betrag(), true);
	}

	/** Mit dem Betrag angepasst an eine neue Währung ({@link Waehrungswechsel#angepasst}). */
	VertragPreis angepasst(Waehrungswechsel wechsel) {
		return new VertragPreis(gueltigAb, wechsel.angepasst(betrag), automatisch);
	}

	Preis preis() {
		return new Preis(gueltigAb, betrag, automatisch ? Preisherkunft.AUTOMATISCH : Preisherkunft.EINGETRAGEN);
	}

}
