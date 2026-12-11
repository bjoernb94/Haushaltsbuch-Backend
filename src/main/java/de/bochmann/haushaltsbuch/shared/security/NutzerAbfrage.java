package de.bochmann.haushaltsbuch.shared.security;

import java.util.UUID;

/**
 * Prüft für die {@link Anmeldung}, ob ein Konto aus Keycloak im Backend registriert ist. Wird vom Modul
 * {@code nutzer} implementiert, damit {@code shared} nicht von diesem Modul abhängt.
 */
public interface NutzerAbfrage {

	/**
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @return ob es den Nutzer im Backend gibt; einen Haushalt braucht er dafür nicht (Schritt 2 der Registrierung)
	 */
	boolean istRegistriert(UUID nutzerId);

}
