package de.bochmann.haushaltsbuch.anmeldung;

public class EmailBereitsVergebenException extends RuntimeException {

	public EmailBereitsVergebenException(String email) {
		super("An account already exists for email address %s.".formatted(email));
	}

}
