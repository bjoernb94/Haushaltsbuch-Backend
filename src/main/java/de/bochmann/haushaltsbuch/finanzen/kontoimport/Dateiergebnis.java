package de.bochmann.haushaltsbuch.finanzen.kontoimport;

/**
 * Was beim Lesen einer Datei herauskam; Bedeutung für die SPA: {@code docs/api/finanzen.md}, Abschnitt „Kontoimport“.
 * Eine Datei, die nicht gelesen wurde, hält den Import nicht auf, sie wird ausgelassen (Spec „Import prüfen“). Nur eine
 * Datei eines anderen Kontos bricht ihn ab (LE-4).
 */
public enum Dateiergebnis {

	/** Gelesen; der Auszug steht in {@code kontoauszug}. */
	GELESEN,

	/** Das Format ist erkannt, die Datei aber kaputt, anders aufgebaut oder mit unplausiblen Werten. */
	NICHT_LESBAR,

	/**
	 * Zu umfangreich für das Backend: Die Datei übersteigt eine Grenze der Bibliothek beim Lesen (etwa Seiten oder
	 * Speicher zum Entpacken), oder das Backend stürzte zweimal an ihr ab. Der Nutzer kann sie aufteilen oder einen
	 * kürzeren Zeitraum exportieren; ein anderer Versuch hilft nicht.
	 */
	ZU_UMFANGREICH,

	/** Mit einem Passwort geschützt. */
	PASSWORT,

	/** In einer anderen Währung als das Konto. */
	ANDERE_WAEHRUNG,

	/** Kein Leser kennt die Datei, auch keiner für die Bank des Kontos. */
	UNBEKANNTES_FORMAT,

	/** Laut IBAN die Datei eines anderen Kontos: Der Import geht zurück auf {@code HOCHLADEN} (LE-4). */
	ANDERES_KONTO;

	/** Ob die Datei übernommen werden kann; die übrigen werden ausgelassen oder brechen ab. */
	public boolean gelesen() {
		return this == GELESEN;
	}

}
