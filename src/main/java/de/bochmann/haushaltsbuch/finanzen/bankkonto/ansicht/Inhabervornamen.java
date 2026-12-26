package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonto;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.SichtbareBankkonten;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Vornamen der Inhaber von Konten, die der Nutzer nur ansehen darf („Konto von Erika“, HR-3). Sie stehen nur in
 * Keycloak und werden je Anfrage gelesen, nicht im Backend gespeichert. Eigene und gemeinsame Konten brauchen keinen.
 */
@Component
class Inhabervornamen {

	private final Identitaetsanbieter identitaetsanbieter;

	Inhabervornamen(Identitaetsanbieter identitaetsanbieter) {
		this.identitaetsanbieter = identitaetsanbieter;
	}

	/**
	 * Je anderem Inhaber ein Aufruf an Keycloak. Wer keinen Vornamen hat oder nicht mehr in Keycloak steht, fehlt.
	 *
	 * @return Vorname je Keycloak-ID des Inhabers
	 * @throws KeycloakNichtErreichbarException wenn Keycloak nicht rechtzeitig antwortet
	 */
	Map<UUID, String> anderer(Collection<Bankkonto> bankkonten, UUID nutzerId) {
		Map<UUID, String> vornamen = new HashMap<>();
		bankkonten.stream()
				.filter(bankkonto -> !SichtbareBankkonten.bearbeitbar(bankkonto, nutzerId))
				.map(Bankkonto::getInhaber)
				.distinct()
				.forEach(inhaber -> identitaetsanbieter.vornameLesen(inhaber)
						.ifPresent(vorname -> vornamen.put(inhaber, vorname)));
		return vornamen;
	}

}
