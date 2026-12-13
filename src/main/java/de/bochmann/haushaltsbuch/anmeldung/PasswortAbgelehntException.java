package de.bochmann.haushaltsbuch.anmeldung;

/**
 * Der Identity Provider hat ein Passwort wegen der Passwortrichtlinie abgelehnt. Keycloak nennt nur die erste
 * verletzte Regel. Wer das Passwort entgegennimmt, meldet sie als Feldfehler an seinem Feld (ADR 0026).
 */
public class PasswortAbgelehntException extends RuntimeException {

	private final Passwortregel regel;

	/** @param meldung englisch, ohne personenbezogene Daten */
	public PasswortAbgelehntException(Passwortregel regel, String meldung) {
		super(meldung);
		this.regel = regel;
	}

	public Passwortregel regel() {
		return regel;
	}

}
