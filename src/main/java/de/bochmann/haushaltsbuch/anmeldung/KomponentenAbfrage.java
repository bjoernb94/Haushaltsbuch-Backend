package de.bochmann.haushaltsbuch.anmeldung;

import de.bochmann.haushaltsbuch.shared.Komponente;

import java.util.Set;
import java.util.UUID;

/**
 * Liefert die gebuchten Komponenten des Haushalts, dem ein Nutzer angehört. Wird vom Modul
 * {@code haushalt} implementiert, damit die Security-Konfiguration nicht von diesem Modul abhängt. Die
 * Implementierung liest höchstens einmal je Anfrage, damit eine Änderung ab der nächsten greift.
 */
public interface KomponentenAbfrage {

	/**
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @return die gebuchten Komponenten, leer für unbekannte Nutzer
	 */
	Set<Komponente> komponentenVon(UUID nutzerId);

}
