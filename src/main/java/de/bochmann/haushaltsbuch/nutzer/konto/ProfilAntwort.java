package de.bochmann.haushaltsbuch.nutzer.konto;

import java.util.Map;

/**
 * Profil des angemeldeten Nutzers: Name und E-Mail aus dem Token der Anmeldung, Sprache, Format und {@code version}
 * aus der Datenbank. Felder siehe {@code docs/api.md}, Abschnitt „Profil“.
 */
record ProfilAntwort(String vorname, String name, String email, Sprache sprache, Format format, long version) {

	static ProfilAntwort aus(Map<String, Object> claims, Nutzer nutzer) {
		return new ProfilAntwort(text(claims, "given_name"), text(claims, "family_name"), text(claims, "email"),
				nutzer.getSprache(), nutzer.getFormat(), nutzer.getVersion());
	}

	/**
	 * Registrierte Nutzer haben alle Angaben; in Keycloak legt niemand Nutzer von Hand an. Fehlt eine, ist
	 * der Nutzer falsch angelegt: Das ergibt 500 mit dem Grund im Log statt {@code null} in der Antwort.
	 */
	private static String text(Map<String, Object> claims, String name) {
		if (claims.get(name) instanceof String wert) {
			return wert;
		}
		throw new IllegalStateException("Login token has no claim " + name + ".");
	}

}
