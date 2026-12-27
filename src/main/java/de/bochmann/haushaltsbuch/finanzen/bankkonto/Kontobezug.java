package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.UUID;

/**
 * Was andere Themen des Moduls (Buchungen, Kontoimport) von einem Bankkonto brauchen, das der Nutzer sehen darf
 * ({@link Bankkonten}); das Konto selbst bleibt in diesem Paket.
 *
 * @param waehrung die Währung aller Beträge des Kontos
 * @param bearbeitbar ob der Nutzer das Konto und seine Buchungen ändern darf ({@link SichtbareBankkonten#bearbeitbar})
 * @param bank für den Kontoimport: welche Formate sich lesen lassen
 * @param iban bereinigt; der Kontoimport vergleicht sie mit der IBAN in den Dateien (LE-4)
 * @param buchungsstand wie beim Laden gelesen ({@link Bankkonten#buchungsstandErhoehen}); die Import-Vorschau nennt
 *        ihn, damit die Übernahme eine veraltete Vorschau erkennt
 */
public record Kontobezug(UUID id, Waehrung waehrung, boolean bearbeitbar, Bank bank, String iban,
		long buchungsstand) {

	static Kontobezug aus(Bankkonto bankkonto, UUID nutzerId) {
		return new Kontobezug(bankkonto.getId(), bankkonto.getWaehrung(),
				SichtbareBankkonten.bearbeitbar(bankkonto, nutzerId), bankkonto.bank(), bankkonto.getIban(),
				bankkonto.getBuchungsstand());
	}

}
