package de.bochmann.haushaltsbuch.nutzer.konto;

import de.bochmann.haushaltsbuch.shared.eingabe.Unbereinigt;
import jakarta.validation.constraints.NotEmpty;

/** Bestätigung des Löschens mit dem Passwort des Kontos. */
record KontoLoeschungAnfrage(@NotEmpty @Unbereinigt String passwort) {

	@Override
	public String toString() {
		// Passwort nicht versehentlich loggen.
		return "KontoLoeschungAnfrage[]";
	}

}
