package de.bochmann.haushaltsbuch.anmeldung;

import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Verwaltung der Benutzerkonten im Identity Provider (Keycloak). Dort liegen E-Mail,
 * Name und Passwort; unsere Datenbank kennt nur die zurückgegebene ID.
 */
public interface Identitaetsanbieter {

	/**
	 * Legt ein Benutzerkonto an.
	 *
	 * @return die ID des Kontos, entspricht später dem Claim {@code sub}
	 * @throws EmailBereitsVergebenException wenn bereits ein Konto mit dieser E-Mail existiert
	 * @throws PasswortAbgelehntException wenn das Passwort gegen eine Regel der Passwortrichtlinie verstößt
	 * @throws RegistrierungAbgelehntException wenn der Identity Provider die Daten aus einem anderen Grund ablehnt
	 * @throws KeycloakNichtErreichbarException wenn der Identity Provider nicht rechtzeitig antwortet;
	 *         das Konto kann dann trotzdem angelegt worden sein (#179)
	 */
	UUID benutzerAnlegen(String email, String passwort, String vorname, String name);

	/**
	 * Löscht das Konto; ein Konto, das es nicht (mehr) gibt, gilt als gelöscht.
	 *
	 * @throws KeycloakNichtErreichbarException wenn der Identity Provider nicht rechtzeitig antwortet; das Konto kann
	 *         dann trotzdem gelöscht worden sein
	 */
	void benutzerLoeschen(UUID id);

	/**
	 * Liest E-Mail und Name des Kontos, für Code ohne Anmeldung des Nutzers (z.&nbsp;B. Jobs); im Request stehen sie im
	 * Token.
	 *
	 * @throws KeycloakNichtErreichbarException wenn der Identity Provider nicht rechtzeitig antwortet
	 * @throws IllegalStateException wenn es das Konto nicht gibt oder eine Angabe fehlt
	 */
	Kontoangaben kontoLesen(UUID id);

	/**
	 * Liest den Vornamen eines anderen Mitglieds, z.&nbsp;B. für „Konto von Erika“.
	 *
	 * @return leer, wenn es das Konto nicht (mehr) gibt oder es keinen Vornamen hat; die Anzeige kommt dann ohne aus
	 * @throws KeycloakNichtErreichbarException wenn der Identity Provider nicht rechtzeitig antwortet
	 */
	Optional<String> vornameLesen(UUID id);

	/**
	 * Passwortrichtlinie des Realms, für die SPA vor dem Absenden. Maßgeblich bleibt die Prüfung beim Anlegen
	 * bzw. Ändern des Passworts (ADR 0026).
	 *
	 * @return die Regeln, nie leer; kurz zwischengespeichert
	 * @throws KeycloakNichtErreichbarException wenn der Identity Provider nicht rechtzeitig antwortet
	 * @throws IllegalStateException wenn die Richtlinie fehlt, nicht gelesen werden darf oder keine Regel ergibt
	 *         (Fehler der Umgebung, #212)
	 */
	List<Passwortregel> passwortregeln();

}
