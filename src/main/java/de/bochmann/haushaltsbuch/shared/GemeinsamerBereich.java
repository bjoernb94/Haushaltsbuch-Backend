package de.bochmann.haushaltsbuch.shared;

import java.util.Set;

/**
 * Endpunkte eines Moduls, das mehrere {@link Komponente}n nutzen, z.&nbsp;B. der Kategorienkatalog für Verträge und
 * Buchungen. Zugriff hat, wer eine der {@link #komponenten()} gebucht hat ({@code SecurityConfig}); die Endpunkte
 * liegen unter {@link #apiPfad()}.
 */
public enum GemeinsamerBereich {

	/** Modul {@code kategorien}. */
	KATEGORIEN("/api/kategorien", Set.of(Komponente.VERTRAGSUEBERSICHT, Komponente.FINANZUEBERSICHT));

	private final String apiPfad;

	private final Set<Komponente> komponenten;

	GemeinsamerBereich(String apiPfad, Set<Komponente> komponenten) {
		this.apiPfad = apiPfad;
		this.komponenten = komponenten;
	}

	/** Pfad, unter dem die Endpunkte des Moduls liegen (ohne {@code /} am Ende). */
	public String apiPfad() {
		return apiPfad;
	}

	/** Mit einer davon ist der Bereich erreichbar. */
	public Set<Komponente> komponenten() {
		return komponenten;
	}

}
