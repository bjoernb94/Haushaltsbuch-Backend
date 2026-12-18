package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.geld.Preisbetrag;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Preisangabe;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;

/**
 * Ein Eintrag der Preisliste beim Anlegen und Ändern; Felder siehe {@code docs/api/vertraege.md}, Abschnitt „Preise“.
 * Die Regeln über die ganze Liste prüfen die Constraints an {@link VertragAnfrage#preise()} und die
 * {@code Vertragsregeln}.
 */
record VertragPreisAnfrage(
		@NotNull @PlausiblesDatum LocalDate gueltigAb,
		@NotNull @Preisbetrag String betrag,
		@Nullable Boolean automatisch) implements Preisangabe {

	/**
	 * Der zu speichernde Eintrag. Automatisch bleibt er nur, wenn es ihn mit gleichem Datum und Betrag schon als
	 * automatischen gibt; hat der Nutzer ihn geändert (oder kennt das Backend ihn nicht), ist er eingetragen.
	 *
	 * @param bisher die gespeicherten Preise des Vertrags; beim Anlegen leer
	 */
	VertragPreis vertragPreis(List<VertragPreis> bisher) {
		var preis = new VertragPreis(gueltigAb, betragAlsZahl(), true);
		boolean bestaetigt = Boolean.TRUE.equals(automatisch) && bisher.contains(preis);
		return new VertragPreis(gueltigAb, betragAlsZahl(), bestaetigt);
	}

}
