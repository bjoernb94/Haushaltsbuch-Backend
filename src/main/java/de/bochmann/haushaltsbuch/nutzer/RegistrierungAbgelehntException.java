package de.bochmann.haushaltsbuch.nutzer;

/**
 * Der Identity Provider hat die Registrierungsdaten abgelehnt, ohne dass sich der Grund einem Feld zuordnen lässt.
 * Verstöße gegen die Passwortrichtlinie sind {@link PasswortAbgelehntException}.
 */
class RegistrierungAbgelehntException extends RuntimeException {

	RegistrierungAbgelehntException(String meldung) {
		super(meldung);
	}

}
