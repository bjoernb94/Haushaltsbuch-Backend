package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.UUID;

/**
 * Was andere Themen des Moduls (Buchungen, später der Kontoimport) von einem Bankkonto brauchen, das der Nutzer sehen
 * darf ({@link Bankkonten}); das Konto selbst bleibt in diesem Paket.
 *
 * @param waehrung die Währung aller Beträge des Kontos
 * @param bearbeitbar ob der Nutzer das Konto und seine Buchungen ändern darf ({@link SichtbareBankkonten#bearbeitbar})
 */
public record Kontobezug(UUID id, Waehrung waehrung, boolean bearbeitbar) {

	static Kontobezug aus(Bankkonto bankkonto, UUID nutzerId) {
		return new Kontobezug(bankkonto.getId(), bankkonto.getWaehrung(),
				SichtbareBankkonten.bearbeitbar(bankkonto, nutzerId));
	}

}
