package de.bochmann.haushaltsbuch.shared;

/**
 * Komponenten der Anwendung, die ein Nutzer bei der Registrierung auswählt.
 * Jede Komponente entspricht einem Fachmodul; dessen Endpunkte liegen unter {@link #apiPfad()}.
 */
public enum Komponente {

	/** Modul {@code buchungen}. */
	FINANZUEBERSICHT("/api/buchungen"),

	/** Modul {@code vertraege}. */
	VERTRAGSUEBERSICHT("/api/vertraege"),

	/** Modul {@code versorgung}. */
	VERSORGUNGSVERTRAEGE("/api/versorgung"),

	/** Modul {@code portfolio}. */
	PORTFOLIO("/api/portfolio");

	private final String apiPfad;

	Komponente(String apiPfad) {
		this.apiPfad = apiPfad;
	}

	/**
	 * Pfad, unter dem die Endpunkte des Moduls liegen (ohne {@code /} am Ende). Zugriff darauf nur mit gebuchter
	 * Komponente ({@code SecurityConfig}).
	 */
	public String apiPfad() {
		return apiPfad;
	}

}
