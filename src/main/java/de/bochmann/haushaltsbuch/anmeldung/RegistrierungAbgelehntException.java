package de.bochmann.haushaltsbuch.anmeldung;

/**
 * Der Identity Provider hat die Registrierungsdaten abgelehnt, ohne dass sich der Grund einem Feld zuordnen lässt.
 * Verstöße gegen die Passwortrichtlinie sind {@link PasswortAbgelehntException}.
 */
public class RegistrierungAbgelehntException extends RuntimeException {

	public RegistrierungAbgelehntException(String meldung) {
		super(meldung);
	}

}
