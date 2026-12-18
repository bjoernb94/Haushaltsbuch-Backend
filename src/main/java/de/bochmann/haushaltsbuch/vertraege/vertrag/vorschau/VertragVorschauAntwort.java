package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.vertraege.berechnung.Berechnungsgrundlage;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragswerte;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisaenderung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Prognosepreis;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ergebnis der Vorschau: was Zusammenfassung und Statuszeilen des Formulars zeigen, gerechnet wie {@code berechnet}
 * eines gespeicherten Vertrags. Felder und wann sie {@code null} sind: {@code docs/api/vertraege.md}, Abschnitt
 * „Vorschau“.
 */
public record VertragVorschauAntwort(
		@Nullable BigDecimal betrag,
		List<VertragVorschauPreisAntwort> preise,
		@Nullable BigDecimal kostenProMonat,
		@Nullable VertragVorschauEigenerAnteil eigenerAnteil,
		@Nullable Preisaenderung naechstePreisaenderung,
		List<Prognosepreis> prognose,
		@Nullable BigDecimal einmalkosten,
		Kuendigung kuendigung,
		@Nullable LocalDate vorschlagNaechsteAm) {

	/** {@code eigenerAnteil} der Vorschau, siehe {@code docs/api/vertraege.md}, Abschnitt „Vorschau“. */
	public record VertragVorschauEigenerAnteil(BigDecimal betrag, @Nullable BigDecimal kostenProMonat) {
	}

	/**
	 * @param grundlage wie nach dem Speichern, siehe {@code Vertragsberechnung#wieGespeichert}
	 * @param anfrage für {@code neu} und den Vorschlag
	 */
	static VertragVorschauAntwort aus(Vertragswerte berechneteWerte, Berechnungsgrundlage grundlage,
			VertragVorschauAnfrage anfrage) {
		var werte = berechneteWerte.fuerAusgabe(anfrage.nachkommastellen());
		var angefragt = anfrage.grundlage().preise() == null ? Set.<LocalDate>of()
				: anfrage.grundlage().preise().preise().stream().map(Preis::gueltigAb).collect(Collectors.toSet());
		var steigerung = anfrage.preissteigerung();
		var vorschlag = anfrage.beginn() != null && steigerung != null && steigerung.rhythmus() != null
				? steigerung.rhythmus().nach(anfrage.beginnAlsDatum())
				: null;
		return new VertragVorschauAntwort(werte.betrag(),
				werte.preise().stream().map(preis -> VertragVorschauPreisAntwort.aus(preis, angefragt)).toList(),
				werte.kostenProMonat(),
				werte.eigenerAnteilBetrag() != null
						? new VertragVorschauEigenerAnteil(werte.eigenerAnteilBetrag(), werte.eigenerAnteilProMonat())
						: null,
				werte.naechstePreisaenderung(), werte.prognose(),
				grundlage.einmalkosten().isEmpty() ? null : werte.einmalkosten(), werte.kuendigung(), vorschlag);
	}

}
