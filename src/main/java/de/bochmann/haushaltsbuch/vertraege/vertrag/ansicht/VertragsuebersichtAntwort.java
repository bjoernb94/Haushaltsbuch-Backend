package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.berechnung.uebersicht.Vertragsuebersicht;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Kennzahlen der Verträge für die Startseite und die Seite „Verträge“, gerechnet in {@link Vertragsuebersicht}.
 * Bedeutung der Felder: {@code docs/api/vertraege.md}, Abschnitt „Übersicht der Verträge“.
 */
public record VertragsuebersichtAntwort(
		int laufendeVertraege,
		Betrag kostenProMonat,
		Betrag kostenImJahr,
		boolean kostenImJahrMitPrognose,
		Betrag einmalkostenImJahr,
		boolean umgerechnet,
		boolean unvollstaendig,
		@Nullable LocalDate kursVom,
		int jahr,
		boolean hatAnteile,
		boolean hatNichtBegonnene,
		List<AnstehendeKuendigung> naechsteKuendigungsfristen) {

	/**
	 * Nur was die Kachel braucht, nicht der ganze Vertrag (Datensparsamkeit); Felder siehe
	 * {@code docs/api/vertraege.md}, Abschnitt „Übersicht der Verträge“.
	 */
	public record AnstehendeKuendigung(
			UUID id,
			String anbieter,
			@Nullable String bezeichnung,
			Betrag betrag,
			Zahlweise zahlweise,
			LocalDate kuendigenBis,
			LocalDate zum,
			boolean dringend) {

		static AnstehendeKuendigung aus(VertragAntwort vertrag) {
			var kuendigung = vertrag.berechnet().kuendigung();
			return new AnstehendeKuendigung(vertrag.id(), vertrag.anbieter(), vertrag.bezeichnung(),
					new Betrag(vertrag.betrag(), vertrag.waehrung()),
					vertrag.zahlweise(), kuendigung.kuendigenBis(), kuendigung.zum(), kuendigung.dringend());
		}

	}

	/** Die Kennzahlen aus der {@link Vertragsuebersicht}, deren Fristen als {@link AnstehendeKuendigung}. */
	static VertragsuebersichtAntwort aus(Vertragsuebersicht<VertragAntwort> uebersicht, int jahr) {
		return new VertragsuebersichtAntwort(uebersicht.laufendeVertraege(), uebersicht.kostenProMonat(),
				uebersicht.kostenImJahr(), uebersicht.kostenImJahrMitPrognose(), uebersicht.einmalkostenImJahr(),
				uebersicht.umgerechnet(), uebersicht.unvollstaendig(), uebersicht.kursVom(), jahr,
				uebersicht.hatAnteile(), uebersicht.hatNichtBegonnene(),
				uebersicht.naechsteKuendigungsfristen().stream().map(AnstehendeKuendigung::aus).toList());
	}

}
