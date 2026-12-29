package de.bochmann.haushaltsbuch.nutzer.konto;

import de.bochmann.haushaltsbuch.anmeldung.Anmeldung;
import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.util.UUID;

/**
 * Löscht das Konto des angemeldeten Nutzers (#16) in drei Schritten:
 * <ol>
 *   <li>Passwort bei Keycloak prüfen. Scheitert das, wird nichts gelöscht; die Prüfung stellt auch sicher, dass
 *   Keycloak erreichbar ist.</li>
 *   <li>In einer Transaktion: Nutzer aus seinem Haushalt entfernen, falls er schon einen hat (war er das letzte
 *   Mitglied, löschen die Module die Daten des Haushalts, {@code HaushaltGeloescht}, sonst die Daten, die ihm gehören,
 *   {@code MitgliedEntfernt}), und den Nutzer löschen. Scheitert etwas, wird alles zurückgerollt.</li>
 *   <li>Erst danach das Konto in Keycloak löschen, weil sich das nicht zurückrollen lässt: Im schlimmsten Fall bleibt
 *   nur das Konto übrig, nie Finanzdaten ohne Konto. Scheitert es, steht die Keycloak-ID im Log und die Antwort sagt
 *   es; eine erneute Anmeldung weist {@code KONTO_UNVOLLSTAENDIG} ab.</li>
 * </ol>
 */
@Service
class KontoLoeschungService {

	/** Feldcode an {@code passwort}, wenn Keycloak das Passwort ablehnt; app-weit für „Passwort stimmt nicht“. */
	static final String PASSWORT_FALSCH = "PasswortFalsch";

	private static final Logger log = LoggerFactory.getLogger(KontoLoeschungService.class);

	private final Anmeldung anmeldung;

	private final Identitaetsanbieter identitaetsanbieter;

	private final NutzerRepository nutzerRepository;

	private final HaushaltService haushaltService;

	private final TransactionOperations transaktion;

	KontoLoeschungService(Anmeldung anmeldung, Identitaetsanbieter identitaetsanbieter,
			NutzerRepository nutzerRepository, HaushaltService haushaltService, TransactionOperations transaktion) {
		this.anmeldung = anmeldung;
		this.identitaetsanbieter = identitaetsanbieter;
		this.nutzerRepository = nutzerRepository;
		this.haushaltService = haushaltService;
		this.transaktion = transaktion;
	}

	/**
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @param email E-Mail aus den Claims, für die Passwortprüfung
	 * @return ob auch das Konto in Keycloak gelöscht ist; die Daten sind in beiden Fällen gelöscht
	 * @throws UngueltigeEingabeException wenn das Passwort falsch ist ({@value #PASSWORT_FALSCH} an {@code passwort})
	 * @throws AnmeldungFehlgeschlagenException wenn Keycloak das Konto gesperrt hat
	 * @throws de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException wenn Keycloak bei der
	 *         Passwortprüfung nicht rechtzeitig antwortet
	 */
	boolean loeschen(UUID nutzerId, String email, String passwort) {
		passwortPruefen(email, passwort);
		transaktion.executeWithoutResult(status -> {
			haushaltService.mitgliedEntfernen(nutzerId);
			nutzerRepository.deleteById(nutzerId);
		});
		log.info("Daten von Konto {} gelöscht.", nutzerId);
		try {
			identitaetsanbieter.benutzerLoeschen(nutzerId);
			log.info("Konto {} in Keycloak gelöscht.", nutzerId);
			return true;
		}
		catch (RuntimeException e) {
			log.error("Konto {} konnte nach dem Löschen der Daten nicht in Keycloak gelöscht werden und muss manuell "
					+ "entfernt werden.", nutzerId, e);
			return false;
		}
	}

	private void passwortPruefen(String email, String passwort) {
		try {
			anmeldung.passwortPruefen(email, passwort);
		}
		catch (AnmeldungFehlgeschlagenException e) {
			throw switch (e.getGrund()) {
				case UNGUELTIG -> new UngueltigeEingabeException("passwort", PASSWORT_FALSCH, "Wrong password.");
				case GESPERRT -> e;
				// Ein angemeldeter Nutzer hat ein eingerichtetes, registriertes Konto (mit oder ohne Haushalt); sonst ein
				// Fehler der Umgebung.
				case NICHT_EINGERICHTET, KONTO_UNVOLLSTAENDIG ->
						new IllegalStateException("Password check failed: " + e.getGrund(), e);
			};
		}
	}

}
