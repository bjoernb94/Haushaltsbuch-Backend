package de.bochmann.haushaltsbuch.nutzer;

/**
 * Der Identity Provider hat ein Passwort wegen der Passwortrichtlinie abgelehnt. Keycloak nennt nur die erste
 * verletzte Regel. Wer das Passwort entgegennimmt, meldet sie als Feldfehler an seinem Feld (ADR 0026).
 */
class PasswortAbgelehntException extends RuntimeException {

	private final Passwortregel regel;

	/** @param meldung englisch, ohne personenbezogene Daten */
	PasswortAbgelehntException(Passwortregel regel, String meldung) {
		super(meldung);
		this.regel = regel;
	}

	Passwortregel regel() {
		return regel;
	}

}
