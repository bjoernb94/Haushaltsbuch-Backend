package de.bochmann.haushaltsbuch.shared.fachdaten;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;

import java.util.Optional;
import java.util.UUID;

/**
 * Liefert den Haushalt eines Nutzers und dessen Währung für den {@link HaushaltKontext}. Wird vom Modul
 * {@code haushalt} implementiert, damit {@code shared} nicht von diesem Modul abhängt.
 * <p>
 * Die Implementierung darf nicht über JPA lesen: Sie läuft, während Hibernate eine Session öffnet
 * und dafür den Haushalt ermittelt. Sie merkt sich das Ergebnis je Anfrage (Hibernate fragt bei jeder Session), ohne
 * Anfrage nicht.
 */
public interface HaushaltAbfrage {

	/**
	 * @param nutzerId Benutzer-ID aus Keycloak (Claim {@code sub})
	 * @return die ID des Haushalts, leer wenn der Nutzer keinem angehört (zwischen den beiden Schritten der
	 *         Registrierung)
	 */
	Optional<UUID> haushaltVon(UUID nutzerId);

	/**
	 * @return die Währung des Haushalts (ADR 0030), leer wenn es ihn nicht gibt
	 */
	Optional<Waehrung> waehrungVon(UUID haushaltId);

}
