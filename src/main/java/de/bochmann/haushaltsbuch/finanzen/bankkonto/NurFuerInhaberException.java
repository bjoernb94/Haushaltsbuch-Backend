package de.bochmann.haushaltsbuch.finanzen.bankkonto;

/**
 * Ein eigenes Konto eines anderen Mitglieds, das für den Haushalt sichtbar ist: ansehen ja, ändern und löschen nur
 * der Inhaber (HR-1 bis HR-3): 403 {@value #CODE}. Gilt auch für seine Buchungen; die Controller, die es liefern,
 * beantworten die Exception selbst.
 */
public class NurFuerInhaberException extends RuntimeException {

	public static final String CODE = "NUR_FUER_INHABER";

	NurFuerInhaberException(String detail) {
		super(detail);
	}

}
