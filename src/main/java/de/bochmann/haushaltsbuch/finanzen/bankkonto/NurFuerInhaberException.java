package de.bochmann.haushaltsbuch.finanzen.bankkonto;

/**
 * Ein eigenes Konto eines anderen Mitglieds, das für den Haushalt sichtbar ist: ansehen ja, ändern und löschen nur
 * der Inhaber (HR-1 bis HR-3): 403 {@code NUR_FUER_INHABER}.
 */
class NurFuerInhaberException extends RuntimeException {

	NurFuerInhaberException(String detail) {
		super(detail);
	}

}
