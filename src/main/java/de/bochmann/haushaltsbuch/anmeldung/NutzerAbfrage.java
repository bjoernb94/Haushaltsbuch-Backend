package de.bochmann.haushaltsbuch.anmeldung;

import java.util.UUID;

/**
 * Prüft für die {@link Anmeldung}, ob ein Konto aus Keycloak im Backend registriert ist. Wird vom Modul
 * {@code nutzer} implementiert, damit {@code anmeldung} nicht von diesem Modul abhängt ({@code nutzer} nutzt
 * {@link Anmeldung} und {@link Identitaetsanbieter}).
 */
public interface NutzerAbfrage {

	/**
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @return ob es den Nutzer im Backend gibt; einen Haushalt braucht er dafür nicht (Schritt 2 der Registrierung)
	 */
	boolean istRegistriert(UUID nutzerId);

}
