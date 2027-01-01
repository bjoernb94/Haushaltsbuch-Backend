package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

/**
 * Haushalt des angemeldeten Nutzers: Anlegen (Schritt 2 der Registrierung), Lesen, Währung und Komponenten ändern (alle
 * {@code HaushaltController}) und ein Mitglied entfernen (Modul {@code nutzer}, Konto löschen).
 */
@Service
public class HaushaltService {

	private final HaushaltRepository haushaltRepository;

	private final ApplicationEventPublisher ereignisse;

	private final HaushaltStandAbfrage haushaltStandAbfrage;

	HaushaltService(HaushaltRepository haushaltRepository, ApplicationEventPublisher ereignisse,
			HaushaltStandAbfrage haushaltStandAbfrage) {
		this.haushaltRepository = haushaltRepository;
		this.ereignisse = ereignisse;
		this.haushaltStandAbfrage = haushaltStandAbfrage;
	}

	/**
	 * Legt einen Haushalt mit dem Nutzer als einzigem Mitglied an; die Fachmodule richten darauf ihre Daten ein
	 * ({@link HaushaltAngelegt}, synchron in dieser Transaktion). Läuft in der Transaktion des Aufrufers, falls
	 * vorhanden.
	 *
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @param waehrung Vorbelegung neuer Fachobjekte und Zielwährung der Summen
	 * @param komponenten die gebuchten Komponenten, mindestens eine
	 * @return die ID des neuen Haushalts
	 * @throws KonfliktException wenn der Nutzer bereits einem Haushalt angehört (409); legen zwei Anfragen
	 *         gleichzeitig an, verhindert es der eindeutige Index auf {@code haushalt_mitglied.nutzer_id}
	 *         (ebenfalls 409)
	 */
	@Transactional
	public UUID anlegen(UUID nutzerId, Waehrung waehrung, Set<Komponente> komponenten) {
		haushaltRepository.findByMitglied(nutzerId).ifPresent(vorhanden -> {
			throw new KonfliktException("User %s already belongs to household %s."
					.formatted(nutzerId, vorhanden.getId()));
		});
		UUID id = haushaltRepository.saveAndFlush(new Haushalt(nutzerId, waehrung, komponenten)).getId();
		ereignisse.publishEvent(new HaushaltAngelegt(id));
		haushaltStandAbfrage.vergessen();
		return id;
	}

	/**
	 * Legt einen Haushalt an wie {@link #anlegen} und liefert ihn für die Antwort.
	 */
	@Transactional
	HaushaltAntwort einrichten(UUID nutzerId, Waehrung waehrung, Set<Komponente> komponenten) {
		UUID id = anlegen(nutzerId, waehrung, komponenten);
		return HaushaltAntwort.aus(haushaltRepository.findById(id).orElseThrow());
	}

	/**
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @throws KeinHaushaltException wenn der Nutzer keinem Haushalt angehört (404)
	 */
	@Transactional(readOnly = true)
	HaushaltAntwort haushalt(UUID nutzerId) {
		return HaushaltAntwort.aus(haushaltVon(nutzerId));
	}

	/**
	 * Ändert die Währung des Haushalts, dem der Nutzer angehört; bestehende Fachobjekte behalten ihre (ADR 0030).
	 *
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @param waehrung die neue Währung; dieselbe wie bisher ändert nichts, auch nicht die Version
	 * @param version die Version, die der Client zuletzt gesehen hat
	 * @return der Haushalt mit der neuen Version
	 * @throws KeinHaushaltException wenn der Nutzer keinem Haushalt angehört (404)
	 * @throws KonfliktException bei veralteter Version (409)
	 */
	@Transactional
	HaushaltAntwort waehrungAendern(UUID nutzerId, Waehrung waehrung, long version) {
		var haushalt = haushaltVon(nutzerId);
		haushalt.versionPruefen(version);
		haushalt.waehrungSetzen(waehrung);
		// Hibernate erhöht die Version erst beim Schreiben; die Antwort braucht schon die neue.
		haushaltRepository.flush();
		haushaltStandAbfrage.vergessen();
		return HaushaltAntwort.aus(haushalt);
	}

	/**
	 * Ersetzt die gebuchten Komponenten des Haushalts, dem der Nutzer angehört. Die Fachdaten
	 * ausgeschalteter Komponenten bleiben erhalten, nur der Zugriff ist gesperrt.
	 *
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @param komponenten die neue Auswahl, mindestens eine; dieselbe wie bisher ändert nichts, auch nicht die Version
	 * @param version die Version, die der Client zuletzt gesehen hat
	 * @return der Haushalt mit der neuen Version
	 * @throws KeinHaushaltException wenn der Nutzer keinem Haushalt angehört (404)
	 * @throws KonfliktException bei veralteter Version (409)
	 */
	@Transactional
	HaushaltAntwort komponentenAendern(UUID nutzerId, Set<Komponente> komponenten, long version) {
		var haushalt = haushaltVon(nutzerId);
		haushalt.versionPruefen(version);
		haushalt.komponentenSetzen(komponenten);
		// Hibernate erhöht die Version erst beim Schreiben; die Antwort braucht schon die neue.
		haushaltRepository.flush();
		haushaltStandAbfrage.vergessen();
		return HaushaltAntwort.aus(haushalt);
	}

	/**
	 * Entfernt den Nutzer aus seinem Haushalt, z.&nbsp;B. weil er sein Konto löscht. War er das letzte Mitglied, wird
	 * der Haushalt gelöscht: Erst löschen die Fachmodule seine Daten ({@link HaushaltGeloescht}, synchron in dieser
	 * Transaktion), dann der Haushalt selbst mit Mitgliedern und Komponenten. Bleiben andere Mitglieder, löschen die
	 * Fachmodule nur die Daten, die ihm gehören ({@link MitgliedEntfernt}, ebenso synchron). Läuft in der Transaktion
	 * des Aufrufers, falls vorhanden; scheitert ein Modul, wird alles zurückgerollt.
	 *
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub}); gehört er keinem Haushalt an, passiert nichts
	 */
	@Transactional
	public void mitgliedEntfernen(UUID nutzerId) {
		haushaltRepository.findByMitglied(nutzerId).ifPresent(haushalt -> {
			if (haushalt.mitgliedEntfernen(nutzerId)) {
				ereignisse.publishEvent(new MitgliedEntfernt(haushalt.getId(), nutzerId));
			}
			else {
				ereignisse.publishEvent(new HaushaltGeloescht(haushalt.getId()));
				haushaltRepository.delete(haushalt);
			}
			haushaltRepository.flush();
			haushaltStandAbfrage.vergessen();
		});
	}

	private Haushalt haushaltVon(UUID nutzerId) {
		return haushaltRepository.findByMitglied(nutzerId)
				.orElseThrow(() -> new KeinHaushaltException("No household for user %s.".formatted(nutzerId)));
	}

}
