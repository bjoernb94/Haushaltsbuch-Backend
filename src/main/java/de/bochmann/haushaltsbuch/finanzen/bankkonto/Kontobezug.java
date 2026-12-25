package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.UUID;

/**
 * Was andere Themen des Moduls (Buchungen, später der Kontoimport) von einem Bankkonto brauchen, das der Nutzer sehen
 * darf ({@link Bankkonten}); das Konto selbst bleibt in diesem Paket.
 *
 * @param waehrung die Währung aller Beträge des Kontos
 */
public record Kontobezug(UUID id, Waehrung waehrung) {

	static Kontobezug aus(Bankkonto bankkonto) {
		return new Kontobezug(bankkonto.getId(), bankkonto.getWaehrung());
	}

}
