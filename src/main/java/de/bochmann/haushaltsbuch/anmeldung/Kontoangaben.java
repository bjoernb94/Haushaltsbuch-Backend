package de.bochmann.haushaltsbuch.anmeldung;

/** Angaben zu einem Konto, wie sie gerade im Identity Provider stehen. */
public record Kontoangaben(String email, String vorname, String name) {

	/** Ohne Werte, damit sie nicht ins Log geraten. */
	@Override
	public String toString() {
		return "Kontoangaben[]";
	}

}
