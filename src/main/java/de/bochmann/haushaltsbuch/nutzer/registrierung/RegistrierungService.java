package de.bochmann.haushaltsbuch.nutzer.registrierung;

import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.PasswortAbgelehntException;
import de.bochmann.haushaltsbuch.nutzer.konto.Format;
import de.bochmann.haushaltsbuch.nutzer.konto.Nutzer;
import de.bochmann.haushaltsbuch.nutzer.konto.NutzerRepository;
import de.bochmann.haushaltsbuch.nutzer.konto.Sprache;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.UUID;

/**
 * Registriert einen Nutzer: Konto im Identity Provider anlegen, dann den Nutzer speichern. Das Konto lässt sich nicht
 * mit dem Speichern zurückrollen; schlägt das Speichern fehl, wird es wieder gelöscht. Einen Haushalt legt die
 * Registrierung nicht an, den richtet der Nutzer danach selbst ein ({@code POST /api/haushalt}); bis dahin ist er
 * angemeldet, sieht aber nur diesen Schritt.
 * <p>
 * Ohne Passwortrichtlinie gibt es keine Registrierung: Keycloak nähme sonst jedes Passwort an (#212).
 */
@Service
class RegistrierungService {

	private static final Logger log = LoggerFactory.getLogger(RegistrierungService.class);

	private final Identitaetsanbieter identitaetsanbieter;

	private final NutzerRepository nutzerRepository;

	private final Clock clock;

	RegistrierungService(Identitaetsanbieter identitaetsanbieter, NutzerRepository nutzerRepository,
			Clock clock) {
		this.identitaetsanbieter = identitaetsanbieter;
		this.nutzerRepository = nutzerRepository;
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
			nutzerRepository.saveAndFlush(new Nutzer(id, clock.instant(), Sprache.aus(anfrage.sprache()),
					Format.aus(anfrage.format())));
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
