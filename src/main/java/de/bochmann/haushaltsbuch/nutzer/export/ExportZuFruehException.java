package de.bochmann.haushaltsbuch.nutzer.export;

/** Der letzte Export wurde gerade erst verschickt: 429 mit Code {@value #CODE}. */
class ExportZuFruehException extends RuntimeException {

	static final String CODE = "EXPORT_ZU_FRUEH";

	ExportZuFruehException() {
		super("The last export was sent less than %d hours ago.".formatted(Datenexport.SPERRE.toHours()));
	}

}
