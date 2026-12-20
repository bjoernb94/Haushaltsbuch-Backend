package de.bochmann.haushaltsbuch.nutzer.export;

/** Stand des Datenexports eines Nutzers. Bedeutung in {@code docs/api.md}, Abschnitt „Daten exportieren“. */
enum Exportstatus {

	/** Noch nie angefordert; nur in der API, nie gespeichert. */
	KEINER,

	OFFEN,

	VERSENDET,

	FEHLGESCHLAGEN

}
