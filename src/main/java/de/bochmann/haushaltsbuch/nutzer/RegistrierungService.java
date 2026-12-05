package de.bochmann.haushaltsbuch.nutzer;

import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.util.UUID;

/**
 * Registriert einen Nutzer in zwei Schritten: Konto im Identity Provider anlegen, dann in einer
 * Transaktion den Nutzer und seinen Haushalt mit den gewählten Komponenten speichern. Das Konto
 * lässt sich nicht in diese Transaktion einbeziehen; schlägt das Speichern fehl, wird es wieder
 * gelöscht.
 * <p>
 * Ohne Passwortrichtlinie gibt es keine Registrierung: Keycloak nähme sonst jedes Passwort an (#212).
 */
@Service
class RegistrierungService {

	private static final Logger log = LoggerFactory.getLogger(RegistrierungService.class);

	private final Identitaetsanbieter identitaetsanbieter;

	private final NutzerRepository nutzerRepository;

	private final HaushaltService haushaltService;

	private final TransactionOperations transaktion;

	private final Clock clock;

	RegistrierungService(Identitaetsanbieter identitaetsanbieter, NutzerRepository nutzerRepository,
			HaushaltService haushaltService, TransactionOperations transaktion, Clock clock) {
		this.identitaetsanbieter = identitaetsanbieter;
		this.nutzerRepository = nutzerRepository;
		this.haushaltService = haushaltService;
		this.transaktion = transaktion;
		this.clock = clock;
	}

	/**
	 * @throws UngueltigeEingabeException wenn das Passwort gegen die Passwortrichtlinie verstößt, als Feldfehler an
	 *         {@code passwort} mit Code und Parametern der Regel
	 * @throws IllegalStateException wenn die Passwortrichtlinie fehlt; dann wird kein Konto angelegt
	 */
	UUID registrieren(RegistrierungAnfrage anfrage) {
		identitaetsanbieter.passwortregeln();
		UUID id;
		try {
			id = identitaetsanbieter.benutzerAnlegen(anfrage.email(), anfrage.passwort(), anfrage.vorname(),
					anfrage.name());
		}
		catch (PasswortAbgelehntException e) {
			throw new UngueltigeEingabeException("passwort", e.regel().code(), e.regel().parameter(), e.getMessage());
		}
		try {
			transaktion.executeWithoutResult(status -> {
				nutzerRepository.saveAndFlush(new Nutzer(id, clock.instant()));
				haushaltService.anlegen(id, anfrage.komponenten());
			});
		}
		catch (RuntimeException e) {
			log.warn("Nutzer {} konnte nicht gespeichert werden, Konto wird wieder gelöscht.", id, e);
			try {
				identitaetsanbieter.benutzerLoeschen(id);
			}
			catch (RuntimeException loeschfehler) {
				log.error("Konto {} konnte nicht gelöscht werden und muss manuell entfernt werden.", id,
						loeschfehler);
				e.addSuppressed(loeschfehler);
			}
			throw e;
		}
		return id;
	}

}
