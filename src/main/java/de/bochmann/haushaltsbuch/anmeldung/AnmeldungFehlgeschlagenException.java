package de.bochmann.haushaltsbuch.anmeldung;

/**
 * Keycloak hat die Anmeldedaten oder die Erneuerung der Sitzung abgelehnt.
 */
public class AnmeldungFehlgeschlagenException extends RuntimeException {

	public enum Grund {

		/** Unbekannte E-Mail-Adresse oder falsches Passwort; bei der Erneuerung: Sitzung beendet. */
		UNGUELTIG,

		/** Konto deaktiviert oder nach zu vielen Fehlversuchen vorübergehend gesperrt. */
		GESPERRT,

		/** Für das Konto stehen in Keycloak noch Pflichtschritte aus ("Required actions"). */
		NICHT_EINGERICHTET,

		/**
		 * Keycloak kennt das Konto, das Backend hat dazu aber keinen Nutzer, z.&nbsp;B. nach einem
		 * Abbruch bei der Registrierung. Erneutes Anmelden hilft nicht, das Konto muss von Hand weg. Ein Nutzer ohne
		 * Haushalt ist dagegen vollständig, er richtet den Haushalt nach der Anmeldung ein.
		 */
		KONTO_UNVOLLSTAENDIG

	}

	private final Grund grund;

	public AnmeldungFehlgeschlagenException(Grund grund, String meldung) {
		super(meldung);
		this.grund = grund;
	}

	public Grund getGrund() {
		return grund;
	}

}
