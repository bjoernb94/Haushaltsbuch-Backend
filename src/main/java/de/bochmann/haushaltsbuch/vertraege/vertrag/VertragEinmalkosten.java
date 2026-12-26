package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrungswechsel;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Einmalkosten;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Einmalkostenangabe;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Ein Eintrag der Einmalkosten, als Zeile in {@code vertrag_einmalkosten} gespeichert. In der API
 * {@code bearbeitung.VertragEinmalkostenAnfrage} bzw. {@code ansicht.VertragEinmalkostenAntwort}.
 *
 * @param bezeichnung wofür die Kosten anfallen, z.&nbsp;B. „Anschlussgebühr“
 */
@Embeddable
public record VertragEinmalkosten(
		@Column(name = "bezeichnung")
		String bezeichnung,
		@Column(name = "betrag", precision = 19, scale = Geld.NACHKOMMASTELLEN)
		BigDecimal betrag,
		@Column(name = "faellig_am")
		LocalDate faelligAm) {

	/** Mit den Nachkommastellen ({@link Geld#normiert}), damit derselbe Eintrag aus Anfrage und Datenbank gleich ist. */
	public VertragEinmalkosten {
		betrag = Geld.normiert(betrag);
	}

	static VertragEinmalkosten aus(Einmalkostenangabe angabe) {
		return new VertragEinmalkosten(angabe.bezeichnung(), angabe.betragAlsZahl(), angabe.faelligAmAlsDatum());
	}

	Einmalkosten einmalkosten() {
		return new Einmalkosten(faelligAm, betrag);
	}

	/** Mit dem Betrag angepasst an eine neue Währung ({@link Waehrungswechsel#angepasst}). */
	VertragEinmalkosten angepasst(Waehrungswechsel wechsel) {
		return new VertragEinmalkosten(bezeichnung, wechsel.angepasst(betrag), faelligAm);
	}

}
