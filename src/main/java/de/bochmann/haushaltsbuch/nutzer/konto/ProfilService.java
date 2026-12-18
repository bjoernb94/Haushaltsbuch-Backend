package de.bochmann.haushaltsbuch.nutzer.konto;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Liest und ändert das Profil des angemeldeten Nutzers. Name und E-Mail kommen aus den Claims des Tokens, die der
 * Controller mitgibt; Sprache und Format aus der Datenbank (ADR 0036).
 */
@Service
class ProfilService {

	private final NutzerRepository nutzerRepository;

	ProfilService(NutzerRepository nutzerRepository) {
		this.nutzerRepository = nutzerRepository;
	}

	@Transactional(readOnly = true)
	ProfilAntwort profil(UUID nutzerId, Map<String, Object> claims) {
		return ProfilAntwort.aus(claims, nutzer(nutzerId));
	}

	/** @throws de.bochmann.haushaltsbuch.shared.fehler.KonfliktException bei veralteter Version (409) */
	@Transactional
	ProfilAntwort spracheAendern(UUID nutzerId, Map<String, Object> claims, Sprache sprache, long version) {
		return aendern(nutzerId, claims, version, nutzer -> nutzer.spracheSetzen(sprache));
	}

	/** @throws de.bochmann.haushaltsbuch.shared.fehler.KonfliktException bei veralteter Version (409) */
	@Transactional
	ProfilAntwort formatAendern(UUID nutzerId, Map<String, Object> claims, Format format, long version) {
		return aendern(nutzerId, claims, version, nutzer -> nutzer.formatSetzen(format));
	}

	private ProfilAntwort aendern(UUID nutzerId, Map<String, Object> claims, long version,
			Consumer<Nutzer> aenderung) {
		var nutzer = nutzer(nutzerId);
		nutzer.versionPruefen(version);
		aenderung.accept(nutzer);
		// Hibernate erhöht die Version erst beim Schreiben; die Antwort braucht schon die neue.
		nutzerRepository.flush();
		return ProfilAntwort.aus(claims, nutzer);
	}

	/**
	 * Angemeldet wird nur, wer registriert ist, und das Löschen des Kontos beendet die Session. Fehlt der Nutzer
	 * trotzdem, ist das ein Fehler (500 mit Grund im Log), kein Zustand, den die SPA behandeln müsste.
	 */
	private Nutzer nutzer(UUID nutzerId) {
		return nutzerRepository.findById(nutzerId)
				.orElseThrow(() -> new IllegalStateException("Logged-in user " + nutzerId + " is not registered."));
	}

}
