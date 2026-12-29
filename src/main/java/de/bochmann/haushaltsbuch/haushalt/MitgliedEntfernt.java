package de.bochmann.haushaltsbuch.haushalt;

import java.util.UUID;

/**
 * Ein Mitglied hat den Haushalt verlassen, z.&nbsp;B. weil es sein Konto gelöscht hat (#368), und der Haushalt bleibt
 * mit anderen Mitgliedern bestehen. Fachmodule löschen darauf die Daten, die diesem Mitglied gehören. Ging das letzte
 * Mitglied, kommt stattdessen {@link HaushaltGeloescht}.
 * <p>
 * Wird synchron in der Transaktion des Entfernens veröffentlicht (ADR 0028): Listener ({@code @EventListener}, ohne
 * eigene Transaktion) laufen darin mit, ein Fehler rollt alles zurück. Im Request gilt schon der Haushalt des
 * angemeldeten Nutzers, also dieser; {@code HaushaltKontext.fuer(...)} ist nicht nötig.
 *
 * @param haushaltId der Haushalt, der bestehen bleibt
 * @param nutzerId Benutzer-ID aus Keycloak des entfernten Mitglieds
 */
public record MitgliedEntfernt(UUID haushaltId, UUID nutzerId) {

}
