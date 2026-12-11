package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/**
 * Der angemeldete Nutzer gehört keinem Haushalt an, hat also Schritt 2 der Registrierung („Haushalt einrichten“)
 * noch nicht abgeschlossen: 404 mit Code {@value Probleme#KEIN_HAUSHALT}. Die SPA zeigt daran die Seite zum
 * Einrichten des Haushalts.
 */
public class KeinHaushaltException extends ErrorResponseException {

	KeinHaushaltException(String detail) {
		super(HttpStatus.NOT_FOUND, Probleme.problem(HttpStatus.NOT_FOUND, Probleme.KEIN_HAUSHALT, detail), null);
	}

}
