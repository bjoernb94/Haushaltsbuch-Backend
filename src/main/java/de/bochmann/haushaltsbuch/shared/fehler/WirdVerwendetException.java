package de.bochmann.haushaltsbuch.shared.fehler;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/**
 * Löschen abgelehnt, weil anderes noch auf den Datensatz verweist: 409 mit Code {@value Probleme#WIRD_VERWENDET}
 * (ADR 0024). Gelöscht wird nichts, auch nicht kaskadiert.
 */
public class WirdVerwendetException extends ErrorResponseException {

	/**
	 * @param detail englische Beschreibung für Entwickler
	 */
	public WirdVerwendetException(String detail) {
		super(HttpStatus.CONFLICT, Probleme.problem(HttpStatus.CONFLICT, Probleme.WIRD_VERWENDET, detail), null);
	}

}
