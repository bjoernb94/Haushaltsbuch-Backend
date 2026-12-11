package de.bochmann.haushaltsbuch.nutzer;

import de.bochmann.haushaltsbuch.shared.security.NutzerAbfrage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Sagt der Anmeldung, ob es zu einem Konto aus Keycloak einen Nutzer gibt. */
@Component
class NutzerRegistriertAbfrage implements NutzerAbfrage {

	private final NutzerRepository nutzerRepository;

	NutzerRegistriertAbfrage(NutzerRepository nutzerRepository) {
		this.nutzerRepository = nutzerRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean istRegistriert(UUID nutzerId) {
		return nutzerRepository.existsById(nutzerId);
	}

}
