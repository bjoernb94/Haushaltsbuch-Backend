package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

/**
 * Eine Buchung aus einem Kontoauszug lässt sich nicht löschen (BU-6, Tabelle in BU): 409 {@value #CODE}. Die SPA bietet
 * es nicht an; der Auszug ist der Beleg, und Gelöschtes käme beim nächsten Import zurück.
 */
class AusKontoauszugException extends RuntimeException {

	static final String CODE = "AUS_KONTOAUSZUG";

	AusKontoauszugException(String detail) {
		super(detail);
	}

}
